package com.mmmo.client.ui.hud;

import com.mmmo.client.ClientMapInfo;
import com.mmmo.client.ClientParty;
import com.mmmo.client.ClientQuests;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.client.ui.menu.MapTexture;
import com.mmmo.client.ui.menu.MenuScreen;
import com.mmmo.client.ui.QuestText;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.party.PartyStatePayload;
import com.mmmo.party.PartyVitalsPayload;
import com.mmmo.quest.QuestSyncPayload;
import com.mmmo.ui.UiLayout.Rect;
import com.mmmo.ui.UiLayout;
import com.mmmo.world.MapInfoPayload;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.WorldMap;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * ミニマップ(画面の右上。依頼者の決定 2026-11-12: オンオフできる形で作る。E8 の「ミニマップなし」を変更)。
 * 全体地図の絵(MapTexture)から自分の周りを切り出す。北が上で固定。自分の向き、依頼の目的地、施設、仲間、目印を出し、下に座標。
 * 設定 minimap と、キー(MinimapKey)・全体地図の頁のボタンで切り替える。本作の世界でだけ出る。
 */
public class MinimapHud implements HudElement {

    /** 映す半径(ブロック)。 */
    public static final int RADIUS = 64;

    /** 今ミニマップを出すか(依頼の追跡の位置を決めるのにも使う)。 */
    public static boolean shown(Minecraft mc) {
        return ClientConfig.MINIMAP.get() && mc.player != null && mc.level != null && mc.level.dimension().equals(ModDimensions.WORLD);
    }

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (!shown(mc)) return;
        LocalPlayer p = mc.player;
        ResourceLocation tex = MapTexture.get();
        Rect r = UiLayout.minimap(g.guiWidth(), g.guiHeight());
        g.blitSprite(com.mmmo.client.ui.UiSprites.CARD, r.x() - 3, r.y() - 3, r.w() + 7, r.h() + 7);
        if (tex == null) return;
        g.enableScissor(r.x(), r.y(), r.right(), r.bottom());
        // 粗い全体の絵を下に敷き、自分の周りの区画(真上から見た平らな細かい絵)を重ねる(2026-12-14: 全体の細かい絵を丸ごと持たない)
        float span = RADIUS * 2F / MapTexture.FLAT_STEP;
        g.blit(tex, r.x(), r.y(), r.w(), r.h(), (float) (WorldMap.u(p.getX()) * MapTexture.FLAT_SIZE) - span / 2F, (float) (WorldMap.v(p.getZ()) * MapTexture.FLAT_SIZE) - span / 2F,
                Math.round(span), Math.round(span), MapTexture.FLAT_SIZE, MapTexture.FLAT_SIZE);
        MapTexture.pumpTiles();
        double s = r.w() / (RADIUS * 2.0), left = p.getX() - RADIUS, top = p.getZ() - RADIUS, tp = MapTexture.TILE_PPB;
        int bl = MapTexture.TILE_BLOCKS;
        for (int tz = (int) Math.floor((top - WorldMap.MIN_Z) / bl); tz <= (int) Math.floor((top + RADIUS * 2 - WorldMap.MIN_Z) / bl); tz++) {
            for (int tx = (int) Math.floor((left - WorldMap.MIN_X) / bl); tx <= (int) Math.floor((left + RADIUS * 2 - WorldMap.MIN_X) / bl); tx++) {
                MapTexture.Tile tl = MapTexture.tile(tx, tz, true, true);
                if (tl == null) continue;
                int x0 = (int) Math.round(r.x() + (WorldMap.MIN_X + tx * bl - left) * s), x1 = (int) Math.round(r.x() + (WorldMap.MIN_X + (tx + 1) * bl - left) * s);
                double ty = WorldMap.MIN_Z + tz * bl - tl.headroom() / tp;
                int y0 = (int) Math.round(r.y() + (ty - top) * s), y1 = (int) Math.round(r.y() + (ty + tl.height() / tp - top) * s);
                g.blit(tl.id(), x0, y0, x1 - x0, y1 - y0, 0, 0, tl.width(), tl.height(), tl.width(), tl.height());
            }
        }
        for (MapInfoPayload.Poi poi : nearbyFacilities(p)) {
            if (!ClientQuests.locked(poi.x(), poi.z())) dot(g, r, p, poi.x(), poi.z(), MenuScreen.roleColor(poi.kind()), false);
        }
        for (QuestSyncPayload.Quest q : ClientQuests.get().quests()) {
            if (q.ready()) {
                QuestSyncPayload.Goal rep = ClientQuests.reportGoal(q);
                if (rep != null) dot(g, r, p, rep.x(), rep.z(), 0xFF000000 | UiTheme.GOAL, true);
                continue;
            }
            for (QuestSyncPayload.Goal goal : q.goals())
                if (!QuestText.done(goal) && (goal.x() != 0 || goal.z() != 0)) dot(g, r, p, goal.x(), goal.z(), 0xFF000000 | UiTheme.GOAL, true);
        }
        for (net.minecraft.core.BlockPos n : com.mmmo.client.fx.GatherSparkle.sensed()) dot(g, r, p, n.getX() + 0.5, n.getZ() + 0.5, GATHER_DOT, false);   // 素材の勘(2026-12-07)
        for (PartyStatePayload.Member mem : ClientParty.get().members()) {
            PartyVitalsPayload.Vital v = ClientParty.vital(mem.id());
            if (v != null && v.sameWorld() && !mem.id().equals(p.getUUID())) dot(g, r, p, v.x(), v.z(), 0xFF5AE0E0, true);
        }
        // 道しるべ: 最後に受けた依頼の目標へ点の線(依頼者の指示 2026-11-16)
        QuestSyncPayload.Goal guide = ClientQuests.guide();
        if (guide != null) {
            int[] to = pos(r, p, guide.x(), guide.z());
            UiDraw.dotted(g, r.centerX(), r.centerY(), to[0], to[1], 0xFF000000 | UiTheme.GOAL, GUIDE_STEP);
        }
        double[] wp = MenuScreen.waypoint();
        if (wp != null) dot(g, r, p, wp[0], wp[1], 0xFFFF5050, true);
        // 自分(中央)と向き
        int cx = r.centerX(), cy = r.centerY();
        com.mmmo.client.ui.PlayerMarker.draw(g, cx, cy, p.getYRot(), 5);
        g.disableScissor();
        g.drawCenteredString(mc.font, "N", cx, r.y() + 1, UiTheme.HUD_TEXT);
        String pos = Mth.floor(p.getX()) + ", " + Mth.floor(p.getZ());
        // 座標は、地図の下の縁に貼った小さな紙
        net.minecraft.client.gui.Font small = com.mmmo.client.ui.BookFont.gui(com.mmmo.client.ui.BookFont.SMALL);
        int pw = small.width(pos) + 10;
        g.blitSprite(com.mmmo.client.ui.UiSprites.CARD_MUSTARD, cx - pw / 2, r.bottom() + 1, pw, 11);
        g.drawString(small, pos, cx - small.width(pos) / 2, r.bottom() + 3, UiTheme.TEXT, false);
    }

    private static final int GUIDE_STEP = 4;
    /** 素材の勘の採集ポイントの印の色。 */
    private static final int GATHER_DOT = 0xFF8EE05A;

    /** 今のチャンクから見えうる施設(PR #4 の軽量化を移した: 2026-11-27)。チャンクか地図の情報が変わった時だけ選び直す。元の描く順のまま。 */
    private MapInfoPayload cachedInfo;
    private int cachedChunkX, cachedChunkZ;
    private final java.util.List<MapInfoPayload.Poi> nearby = new java.util.ArrayList<>();

    private java.util.List<MapInfoPayload.Poi> nearbyFacilities(LocalPlayer player) {
        var chunk = player.chunkPosition();
        MapInfoPayload info = ClientMapInfo.get();
        if (info == cachedInfo && chunk.x == cachedChunkX && chunk.z == cachedChunkZ) return nearby;
        cachedInfo = info;
        cachedChunkX = chunk.x;
        cachedChunkZ = chunk.z;
        nearby.clear();
        for (MapInfoPayload.Poi poi : info.pois())
            if (!MapInfoPayload.ZONE.equals(poi.kind()) && poi.x() >= chunk.getMinBlockX() - RADIUS && poi.x() <= chunk.getMaxBlockX() + RADIUS
                    && poi.z() >= chunk.getMinBlockZ() - RADIUS && poi.z() <= chunk.getMaxBlockZ() + RADIUS) nearby.add(poi);
        return nearby;
    }

    /** 地図の上の場所(範囲の外は縁に寄せる)。 */
    private static int[] pos(Rect r, LocalPlayer p, double x, double z) {
        double dx = (x - p.getX()) / RADIUS, dz = (z - p.getZ()) / RADIUS;
        double far = Math.max(Math.abs(dx), Math.abs(dz));
        if (far > 1) {
            dx /= far;
            dz /= far;
        }
        return new int[] {r.centerX() + (int) Math.round(dx * (r.w() / 2.0 - 2)), r.centerY() + (int) Math.round(dz * (r.h() / 2.0 - 2))};
    }

    /** 印を打つ。edge = 範囲の外でも、縁に寄せて出すか(依頼・仲間・目印)。 */
    private static void dot(GuiGraphics g, Rect r, LocalPlayer p, double x, double z, int color, boolean edge) {
        double dx = (x - p.getX()) / RADIUS, dz = (z - p.getZ()) / RADIUS;
        double far = Math.max(Math.abs(dx), Math.abs(dz));
        if (far > 1) {
            if (!edge) return;
            dx /= far;
            dz /= far;
        }
        int px = r.centerX() + (int) Math.round(dx * (r.w() / 2.0 - 2)), py = r.centerY() + (int) Math.round(dz * (r.h() / 2.0 - 2));
        g.fill(px - 2, py - 2, px + 2, py + 2, 0xFF202028);
        g.fill(px - 1, py - 1, px + 1, py + 1, color);
    }
}
