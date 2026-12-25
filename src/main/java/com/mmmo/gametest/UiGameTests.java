package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** UI の配置のテスト。配置は純関数(UiLayout)なので、画面なしで全部の GUI 倍率を確かめられる。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class UiGameTests {

    /** よくある窓の大きさ(画素)。 */
    private static final int[][] WINDOWS = {{854, 480}, {1280, 720}, {1366, 768}, {1920, 1080}, {2560, 1440}, {3840, 2160}};
    /** 画面(枠)の望む大きさの例: 小・標準・大(大は狭い倍率で必ず縮む)。 */
    private static final int[][] PANELS = {{180, 120}, {260, 180}, {420, 260}};

    /** 全部の GUI 倍率で、枠と HUD が画面に収まる。 */
    @GameTest(template = "empty")
    public static void layoutFitsEveryGuiScale(GameTestHelper helper) {
        int cases = 0;
        for (int[] win : WINDOWS) {
            for (int scale = 1; scale <= 8; scale++) {
                int w = win[0] / scale, h = win[1] / scale;
                if (w < UiLayout.MIN_SCREEN_W || h < UiLayout.MIN_SCREEN_H) break;
                checkScreen(w, h);
                cases++;
            }
        }
        checkScreen(UiLayout.MIN_SCREEN_W, UiLayout.MIN_SCREEN_H);
        T.check(cases >= 15, "確かめた画面の数が少なすぎる: " + cases);
        helper.succeed();
    }

    private static void checkScreen(int w, int h) {
        String at = "(画面 " + w + "×" + h + ")";
        for (int[] want : PANELS) {
            Rect p = UiLayout.panel(w, h, want[0], want[1]);
            T.check(p.inside(w, h), "枠が画面の外 " + at + ": " + p);
            T.check(p.x() >= UiLayout.MARGIN && p.y() >= UiLayout.MARGIN && w - p.right() >= UiLayout.MARGIN && h - p.bottom() >= UiLayout.MARGIN, "枠の余白が足りない " + at + ": " + p);
            T.check(p.w() <= want[0] && p.h() <= want[1], "枠が望みより大きい " + at + ": " + p);
            T.check(Math.abs((w - p.right()) - p.x()) <= 1 && Math.abs((h - p.bottom()) - p.y()) <= 1, "枠が中央にない " + at + ": " + p);
            // 画面の上に出す知らせの札(2026-12-09): 短い文も長い文も画面の中。枠の下に入る時は枠に掛からない
            for (int textW : new int[] {40, 200, 2000}) {
                Rect n = UiLayout.notice(p, w, h, textW);
                T.check(n.inside(w, h) && n.h() == UiLayout.NOTICE_H, "知らせの札が画面の外 " + at + ": " + n);
                T.check(n.y() + n.h() > p.bottom() - UiLayout.NOTICE_H - UiLayout.NOTICE_GAP, "知らせの札が枠の中へ入り過ぎ " + at + ": " + n);
                if (h - p.bottom() >= UiLayout.NOTICE_GAP + UiLayout.NOTICE_H + UiLayout.NOTICE_EDGE) T.check(!n.intersects(p), "知らせの札が枠に掛かる " + at + ": " + n);
            }
        }
        UiLayout.Vitals v = UiLayout.vitals(w, h);
        T.check(v.hp().inside(w, h) && v.mana().inside(w, h), "HUD のゲージが画面の外 " + at);
        T.check(!v.hp().intersects(v.mana()), "体力とマナのゲージが重なる " + at);
        Rect hb = UiLayout.hotbar(w, h);
        T.check(v.level().inside(w, h) && !v.level().intersects(v.mana()) && !v.level().intersects(v.hp()), "レベルの六角形 " + at + ": " + v.level());
        T.check(v.hp().x() < v.level().x() && v.level().right() < v.mana().x(), "左に体力・中央にレベル・右にマナ " + at);
        T.check(Math.abs(v.level().centerX() - hb.centerX()) <= 1, "レベルがホットバーの中央にない " + at);
        T.check(v.hp().x() >= hb.x() && v.mana().right() <= hb.right() && v.level().bottom() <= hb.y(), "段がホットバーの幅とその上に収まらない " + at);
        T.check(hb.y() - v.level().y() <= UiLayout.HOTBAR_ROWS_H, "段がホットバーの上に空けた高さを超える " + at);
        Rect vanilla = new Rect(hb.x(), hb.y() - UiLayout.HOTBAR_ROWS_H, hb.w(), hb.h() + UiLayout.HOTBAR_ROWS_H);
        UiLayout.SkillBar bar = UiLayout.skillBar(w, h);
        T.check(bar.slots().size() == 5 && bar.bounds().inside(w, h) && UiLayout.ultBar(w, h).inside(w, h), "スキルの枠の数・必殺ゲージ " + at);
        T.check(!bar.bounds().intersects(UiLayout.hotbarShown(w, h)) && !bar.bounds().intersects(v.hp()) && !bar.bounds().intersects(v.mana()), "スキルの台がホットバーの台・体力・マナに重なる " + at);
        T.check(UiLayout.ultBar(w, h).bottom() <= hb.y() && UiLayout.ultBar(w, h).y() >= v.hp().bottom(), "必殺ゲージがホットバーと体力・マナの間に無い " + at);
        if (w >= 426) T.check(bar.bounds().x() == UiLayout.hotbarShown(w, h).right() && bar.bounds().bottom() == h, "スキルの枠がホットバーのすぐ右隣に無い " + at + ": " + bar.bounds());
        for (int i = 0; i < bar.slots().size(); i++) {
            Rect s = bar.slots().get(i);
            T.check(s.inside(w, h) && !s.intersects(vanilla), "スキルの枠 " + i + " " + at + ": " + s);
            for (int j = i + 1; j < bar.slots().size(); j++) T.check(!s.intersects(bar.slots().get(j)), "スキルの枠が重なる " + at);
        }
        Rect tr = UiLayout.tracker(w, h);
        T.check(tr.inside(w, h) && tr.h() >= 40 && !tr.intersects(bar.bounds()) && !tr.intersects(v.hp()), "依頼の追跡 " + at + ": " + tr);
        // ミニマップ: 画面の中、依頼の追跡(ミニマップあり)・スキルの枠・状態異常の印と重ならない
        Rect mini = UiLayout.minimap(w, h);
        Rect trMini = UiLayout.tracker(w, h, true);
        T.check(mini.inside(w, h) && mini.w() == mini.h() && mini.w() >= UiLayout.MINIMAP_MIN && !mini.intersects(bar.bounds()), "ミニマップ " + at + ": " + mini);
        T.check(trMini.inside(w, h) && trMini.h() >= 30 && trMini.y() >= mini.bottom() + UiLayout.MINIMAP_LABEL_H && !trMini.intersects(mini) && !trMini.intersects(bar.bounds()), "依頼の追跡(ミニマップあり) " + at + ": " + trMini);
        T.check(UiLayout.tracker(w, h, false).equals(tr), "ミニマップなしの依頼の追跡が変わった " + at);
        // 所持金: 画面の中、ミニマップと座標の行・依頼の追跡・スキルの枠・状態異常の印・ボスの帯の幅と重ならない(2026-12-24)
        for (boolean shown : new boolean[] {true, false}) {
            Rect wallet = UiLayout.wallet(w, h, shown);
            T.check(wallet.inside(w, h) && wallet.w() >= 50 && !wallet.intersects(UiLayout.tracker(w, h, shown)) && !wallet.intersects(bar.bounds())
                    && wallet.x() >= (w + UiLayout.BOSS_BAR_W) / 2, "所持金 " + at + " " + shown + ": " + wallet);
            if (shown) T.check(wallet.y() >= mini.bottom() + UiLayout.MINIMAP_LABEL_H, "所持金が座標の行と重なる " + at);
            for (int i = 0; i < UiLayout.STATUS_MAX * 2; i++) T.check(!wallet.intersects(UiLayout.statusIcon(w, h, i)), "所持金が状態異常の印と重なる " + at);
        }
        for (int i = 0; i < UiLayout.STATUS_MAX * 2; i++) T.check(!mini.intersects(UiLayout.statusIcon(w, h, i)), "ミニマップが状態異常の印と重なる " + at);
        Rect dn = UiLayout.downed(w, h);
        T.check(dn.inside(w, h) && !dn.intersects(vanilla) && !dn.intersects(bar.bounds()) && !dn.intersects(v.hp()), "戦闘不能の案内 " + at + ": " + dn);
        // 仲間の枠(本人を除く最大 5 人): 画面の中、バニラの段・スキルの枠・依頼の追跡・状態異常の印(2 段)と重ならない
        for (int i = 0; i < UiLayout.PARTY_ROWS; i++) {
            Rect pr = UiLayout.partyRow(w, h, i);
            T.check(pr.inside(w, h) && pr.w() >= 60 && !pr.intersects(vanilla) && !pr.intersects(bar.bounds()) && !pr.intersects(tr) && !pr.intersects(v.hp()), "仲間の枠 " + i + " " + at + ": " + pr);
            if (i > 0) T.check(!pr.intersects(UiLayout.partyRow(w, h, i - 1)), "仲間の枠が重なる " + at);
            for (int k = 0; k < 16; k++) T.check(!pr.intersects(UiLayout.statusIcon(w, h, k)), "仲間の枠が状態異常の印と重なる " + at);
        }
        for (int i = 0; i < 16; i++) {
            Rect s = UiLayout.statusIcon(w, h, i);
            T.check(s.inside(w, h) && !s.intersects(v.level()) && !s.intersects(v.hp()) && !s.intersects(tr) && !s.intersects(bar.bounds()), "状態異常の印 " + i + " " + at + ": " + s);
        }
    }

    /** レベルの六角形: 周の点は 0 と 1 で上の頂点、半分で下の頂点。周の点は全部、六角形の中の範囲の端にある。 */
    @GameTest(template = "empty")
    public static void levelHexagonGeometry(GameTestHelper helper) {
        Rect box = new Rect(100, 50, UiLayout.LEVEL_W, UiLayout.LEVEL_H);
        float[] top = UiLayout.hexPoint(box, 0F), end = UiLayout.hexPoint(box, 1F), half = UiLayout.hexPoint(box, 0.5F);
        T.near(top[0], box.x() + box.w() / 2F, 1e-4, "上の頂点の x");
        T.near(top[1], box.y(), 1e-4, "上の頂点の y");
        T.near(end[0], top[0], 1e-4, "一周で上へ戻る x");
        T.near(end[1], top[1], 1e-4, "一周で上へ戻る y");
        T.near(half[1], box.bottom(), 1e-4, "半分で下の頂点");
        T.check(UiLayout.hexPoint(box, 0.1F)[0] > top[0], "時計回り(最初は右へ進む)");
        for (int i = 0; i <= 60; i++) {
            float[] p = UiLayout.hexPoint(box, i / 60F);
            float[] span = UiLayout.hexSpan(box, p[1]);
            T.check(span != null && (Math.abs(p[0] - span[0]) < 0.05F || Math.abs(p[0] - span[1]) < 0.05F), "周の点が六角形の端にない: t=" + (i / 60F));
        }
        T.check(UiLayout.hexSpan(box, box.y() - 1) == null && UiLayout.hexSpan(box, box.bottom() + 1) == null, "六角形の外の行");
        helper.succeed();
    }

    /** 四角の基本(当たり判定・内側への縮小)。 */
    @GameTest(template = "empty")
    public static void rectBasics(GameTestHelper helper) {
        Rect r = new Rect(10, 20, 30, 40);
        T.check(r.contains(10, 20) && r.contains(39.9, 59.9) && !r.contains(40, 20) && !r.contains(10, 60), "contains の端の扱い");
        T.check(r.inset(5).equals(new Rect(15, 25, 20, 30)), "inset");
        T.check(r.inset(100).w() == 0 && r.inset(100).h() == 0, "inset は負の大きさにならない");
        T.check(r.intersects(new Rect(39, 59, 5, 5)) && !r.intersects(new Rect(40, 20, 5, 5)), "intersects の端の扱い");
        // タブの幅(2026-11-26): 文字 + 余白、余りを等しく分けて全部の幅いっぱい。足りなければ文字 + 余白のまま
        int[] tw = com.mmmo.ui.UiLayout.tabWidths(new int[] {20, 60, 20, 40}, 300, 4, 16);
        T.check(java.util.Arrays.stream(tw).sum() + 12 == 300 && tw[1] > tw[0] && tw[1] - tw[0] == 40, "タブの幅: " + java.util.Arrays.toString(tw));
        T.check(java.util.Arrays.equals(com.mmmo.ui.UiLayout.tabWidths(new int[] {100, 100}, 150, 4, 16), new int[] {116, 116}), "足りない時のタブの幅");
        helper.succeed();
    }

    /** 町に入った判定: 半径の中で入る、余りの分は居続け、外へ出たら外。町を移ると新しい町。都・町・村・リーフェの町が全部入る。 */
    @GameTest(template = "empty")
    public static void townTitleOnEntry(GameTestHelper helper) {
        com.mmmo.world.WorldLayout.Site s = com.mmmo.world.WorldLayout.settlement("torva");
        T.check(s != null, "トルヴァが無い");
        T.check("torva".equals(com.mmmo.ui.TownEntry.townAt(s.x(), s.z(), null)), "真ん中で入らない");
        double edge = s.radius() + com.mmmo.ui.TownEntry.LEAVE_MARGIN / 2;
        T.check(com.mmmo.ui.TownEntry.townAt(s.x() + edge, s.z(), null) == null, "外なのに入った");
        T.check("torva".equals(com.mmmo.ui.TownEntry.townAt(s.x() + edge, s.z(), "torva")), "境の余りで出てしまう");
        T.check(com.mmmo.ui.TownEntry.townAt(s.x() + s.radius() + com.mmmo.ui.TownEntry.LEAVE_MARGIN + 2, s.z(), "torva") == null, "出ても居る扱い");
        com.mmmo.world.WorldLayout.Site h = com.mmmo.world.WorldLayout.settlement("hanamiya");
        T.check("hanamiya".equals(com.mmmo.ui.TownEntry.townAt(h.x(), h.z(), "torva")), "別の町に入っても前の町のまま");
        T.check(com.mmmo.ui.TownEntry.towns().size() == 1 + com.mmmo.world.WorldLayout.SETTLEMENTS.size() + com.mmmo.world.WorldLayout.CITIES.size() + 1 + com.mmmo.world.FishPonds.ALL.size(), "町の数");   // 主の池(題名だけ。2026-12-13)
        helper.succeed();
    }

    /** 羅針盤の針: 向いている方の目標は真上、右の目標は +90、後ろは ±180、左は -90(依頼者の決定 2026-11-29)。台の左端に収まり、利き手でない手の枠があれば左へ逃げる。 */
    @GameTest(template = "empty")
    public static void compassNeedlePointsAtTarget(GameTestHelper helper) {
        // 南(+z)を向く(yaw 0)。右は西(-x)
        T.check(Math.abs(UiLayout.compassDeg(0, 0, 0F, 0, 10)) < 0.01F, "前が 0 でない");
        T.check(Math.abs(UiLayout.compassDeg(0, 0, 0F, -10, 0) - 90F) < 0.01F, "右が 90 でない");
        T.check(Math.abs(UiLayout.compassDeg(0, 0, 0F, 10, 0) + 90F) < 0.01F, "左が -90 でない");
        T.check(Math.abs(Math.abs(UiLayout.compassDeg(0, 0, 0F, 0, -10)) - 180F) < 0.01F, "後ろが 180 でない");
        // 西(yaw 90)を向くと、西の目標は前、北(-z)は右
        T.check(Math.abs(UiLayout.compassDeg(5, 5, 90F, -20, 5)) < 0.01F, "向きを変えた前が 0 でない");
        T.check(Math.abs(UiLayout.compassDeg(5, 5, 90F, 5, -20) - 90F) < 0.01F, "向きを変えた右が 90 でない");
        // 何周回った yaw でも -180〜180
        float d = UiLayout.compassDeg(0, 0, 720F + 45F, 0, 10);
        T.check(d > -180F && d <= 180F && Math.abs(d + 45F) < 0.01F, "yaw が大きい時に丸まらない: " + d);
        UiLayout.Rect hb = UiLayout.hotbar(427, 240);
        UiLayout.Rect c = UiLayout.compass(427, 240, false), c2 = UiLayout.compass(427, 240, true);
        T.check(c.right() <= hb.x() && c.x() >= 0 && c.bottom() <= 240, "羅針盤が台の左端に収まらない");
        T.check(c2.right() <= hb.x() - 29 && c2.x() >= 0, "利き手でない手の枠と重なる");
        helper.succeed();
    }
}
