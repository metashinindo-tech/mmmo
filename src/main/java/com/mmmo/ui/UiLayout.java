package com.mmmo.ui;

/**
 * 画面の配置の計算(純関数)。描画のクラスに触れないので、サーバーの GameTest でも確かめられる。
 * 座標は GUI 倍率を掛けた後の画面の単位(Screen の width / height と同じ)。GUI 倍率を変えても、ここの結果が画面に収まれば崩れない。
 */
public final class UiLayout {

    /** 画面の端から空ける幅。 */
    public static final int MARGIN = 6;
    /** GUI 倍率を上げた時の画面の最小の大きさ(Minecraft は 320×240 を下回る倍率を選ばせない)。 */
    public static final int MIN_SCREEN_W = 320, MIN_SCREEN_H = 240;

    /** 状態異常の印の並びの左上(画面の左上)。 */
    public static final int VITALS_X = 8, VITALS_Y = 8;

    /**
     * ホットバーの上の段(依頼者の指定 2026-11-11: 左に体力、中央にレベル、右にマナ)。
     * レベルは六角形(幅 LEVEL_W・高さ LEVEL_H。下の端はホットバーの上 VITALS_GAP)。体力とマナは木の枠(高さ VITALS_H。上に数、下にゲージ)で、
     * ホットバーの台(FRAME)の上に乗る。段の幅はホットバーと同じ。六角形との間は LEVEL_SIDE_GAP(依頼者の指示 2026-11-24「写真のように」)。
     */
    public static final int LEVEL_W = 24, LEVEL_H = 26, VITALS_H = 20, VITALS_GAP = 1, LEVEL_SIDE_GAP = 6;
    /** ホットバーの台(tools/gen_hud.py の hud_frame): 幅・高さ・ホットバーより上の厚み・左の張り出し。必殺ゲージは台の上の溝(左右 ULT_SIDE 張り出し・高さ ULT_H。依頼者の指示 2026-11-24)。 */
    public static final int FRAME_W = 222, FRAME_H = 27, FRAME_TOP = 5, FRAME_SIDE = 20, ULT_SIDE = 4, ULT_H = 3;
    /** 状態異常の印の大きさと間隔、一列の最大数。 */
    public static final int STATUS_ICON = 18, STATUS_STEP = 20, STATUS_MAX = 8, STATUS_ROW_H = STATUS_ICON + 10;
    /** スキルの枠の大きさ・間・必殺技の前の空き・後ろの木の台の縁(必殺ゲージはホットバーの台の溝。2026-11-24)。 */
    public static final int SLOT = 20, SLOT_GAP = 2, ULT_GAP = 4, PLATE = 3;
    /** バニラのホットバーの大きさと、その上の段(本作の体力・レベル・マナ)に空けておく高さ。 */
    public static final int HOTBAR_W = 182, HOTBAR_H = 22, HOTBAR_ROWS_H = 30;
    /** 依頼の追跡の幅(最大)と、上端(ボスの体力の帯 2 本の下)。 */
    public static final int TRACKER_W = 150, TRACKER_Y = 52;

    /** 四角。 */
    public record Rect(int x, int y, int w, int h) {
        public int right() {
            return x + w;
        }

        public int bottom() {
            return y + h;
        }

        public int centerX() {
            return x + w / 2;
        }

        public int centerY() {
            return y + h / 2;
        }

        public boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }

        public boolean intersects(Rect o) {
            return x < o.right() && o.x < right() && y < o.bottom() && o.y < bottom();
        }

        /** 点が中にあるか。 */
        public boolean has(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }

        /** 画面の中に収まっているか。 */
        public boolean inside(int screenW, int screenH) {
            return x >= 0 && y >= 0 && right() <= screenW && bottom() <= screenH && w > 0 && h > 0;
        }

        /** 各辺を n だけ内側へ。 */
        public Rect inset(int n) {
            return new Rect(x + n, y + n, Math.max(0, w - 2 * n), Math.max(0, h - 2 * n));
        }
    }

    /** HUD の体力とマナのゲージと、レベルの六角形(を囲む四角)。 */
    public record Vitals(Rect hp, Rect mana, Rect level) {}

    /** HUD のスキルの枠(4 + 必殺技)。bounds は後ろの木の台(枠の周り PLATE)。 */
    public record SkillBar(java.util.List<Rect> slots) {
        public Rect bounds() {
            Rect a = slots.get(0), b = slots.get(slots.size() - 1);
            return new Rect(a.x() - PLATE, a.y() - PLATE, b.right() - a.x() + 2 * PLATE, a.h() + 2 * PLATE);
        }
    }

    private UiLayout() {}

    /** 店の画面: 端の余白・上の段の高さ・札の大きさと間・下の説明の高さ・札の列の下限と上限・左の店の名前の幅。 */
    public static final int SHOP_EDGE = 14, SHOP_TOP = 17, CARD_W = 60, CARD_H = 60, CARD_GAP = 6, SHOP_INFO = 52, SHOP_COLS_MIN = 2, SHOP_COLS_MAX = 5, SHOP_NAME_W = 124;

    /** 店の品の札の並び(列・段・置く所)と、下の説明の紙。 */
    public record ShopGrid(int cols, int rows, Rect body, Rect info) {
        /** 見えている中で k 番目の札。 */
        public Rect card(int k) {
            return new Rect(body.x() + (k % cols) * (CARD_W + CARD_GAP), body.y() + (k / cols) * (CARD_H + CARD_GAP), CARD_W, CARD_H);
        }
    }

    /** 札は画面の右半分に寄せる(真ん中に居る店の人を隠さない)。 */
    public static ShopGrid shop(int screenW, int screenH) {
        int step = CARD_W + CARD_GAP, cols = Math.max(SHOP_COLS_MIN, Math.min(SHOP_COLS_MAX, (screenW / 2 - SHOP_EDGE + CARD_GAP + 2) / step));
        int w = cols * step - CARD_GAP, x = screenW - SHOP_EDGE - 6 - w, y = SHOP_EDGE + SHOP_TOP + 8, infoY = screenH - SHOP_EDGE - SHOP_INFO;
        int rows = Math.max(1, (infoY - y) / (CARD_H + CARD_GAP));
        return new ShopGrid(cols, rows, new Rect(x, y, w, rows * (CARD_H + CARD_GAP) - CARD_GAP), new Rect(x, infoY, w, SHOP_INFO));
    }

    /** 専用の画面の上に出す知らせの札(client/ui/ScreenNotice): 高さ・文字の左右の余白・枠との間・画面の端との間。 */
    public static final int NOTICE_H = 13, NOTICE_PAD = 6, NOTICE_GAP = 2, NOTICE_EDGE = 1;

    /** 知らせの札の位置: 枠のすぐ下の真ん中。下に入らなければ画面の下の端へ寄せる(枠の縁に掛かる)。幅は文字に合わせ、画面からはみ出さない。 */
    public static Rect notice(Rect panel, int screenW, int screenH, int textW) {
        int w = Math.max(1, Math.min(screenW - NOTICE_EDGE * 2, textW + NOTICE_PAD * 2));
        int x = Math.max(NOTICE_EDGE, Math.min(panel.centerX() - w / 2, screenW - NOTICE_EDGE - w));
        int y = Math.max(0, Math.min(panel.y() + panel.h() + NOTICE_GAP, screenH - NOTICE_EDGE - NOTICE_H));
        return new Rect(x, y, w, NOTICE_H);
    }

    /** 画面の中央に置く枠。望む大きさが画面に収まらなければ、余白を残して縮める。 */
    public static Rect panel(int screenW, int screenH, int wantW, int wantH) {
        int w = Math.max(1, Math.min(wantW, screenW - 2 * MARGIN));
        int h = Math.max(1, Math.min(wantH, screenH - 2 * MARGIN));
        return new Rect((screenW - w) / 2, (screenH - h) / 2, w, h);
    }

    /** ホットバーの上の段: 左に体力、中央にレベルの六角形、右にマナ。幅はホットバーに揃える。 */
    public static Vitals vitals(int screenW, int screenH) {
        Rect hb = hotbar(screenW, screenH);
        Rect level = new Rect(hb.centerX() - LEVEL_W / 2, hb.y() - VITALS_GAP - LEVEL_H, LEVEL_W, LEVEL_H);
        int barY = hb.y() - FRAME_TOP - VITALS_H;
        int barW = Math.max(1, level.x() - LEVEL_SIDE_GAP - hb.x());
        Rect hp = new Rect(hb.x(), barY, barW, VITALS_H);
        Rect mana = new Rect(level.right() + LEVEL_SIDE_GAP, barY, Math.max(1, hb.right() - level.right() - LEVEL_SIDE_GAP), VITALS_H);
        return new Vitals(hp, mana, level);
    }

    /** ホットバーの台(ホットバーの後ろ。画面の下の端まで)。 */
    public static Rect hotbarFrame(int screenW, int screenH) {
        Rect hb = hotbar(screenW, screenH);
        return new Rect(hb.x() - FRAME_SIDE, hb.y() - FRAME_TOP, FRAME_W, FRAME_H);
    }

    /** 羅針盤(台の左端。tools/gen_hud.py の hud_compass)の大きさと、利き手でない手の枠を避けて左へずらす量。 */
    public static final int COMPASS = 22, COMPASS_SHIFT = 27;

    /** 羅針盤(ホットバーの台の左端。利き手でない手の枠が左に出ている時は、その左へずらす: 依頼者の決定 2026-11-29)。 */
    public static Rect compass(int screenW, int screenH, boolean offhandLeft) {
        Rect hb = hotbar(screenW, screenH);
        return new Rect(hb.x() - 25 - (offhandLeft ? COMPASS_SHIFT : 0), hb.y() - 1, COMPASS, COMPASS);
    }

    /**
     * 羅針盤の針の向き(度。0 = 画面の上 = 向いている方、正 = 時計回り = 右)。yaw はマインクラフトの向き(南が 0、右へ回ると増える)(純関数)。
     */
    public static float compassDeg(double px, double pz, float yaw, double tx, double tz) {
        double target = Math.toDegrees(Math.atan2(-(tx - px), tz - pz));
        double d = (target - yaw) % 360.0;
        if (d > 180.0) d -= 360.0;
        if (d <= -180.0) d += 360.0;
        return (float) d;
    }

    /** 必殺ゲージ(台の上の溝。ホットバーと体力・マナの枠の間)。 */
    public static Rect ultBar(int screenW, int screenH) {
        Rect hb = hotbar(screenW, screenH);
        return new Rect(hb.x() - ULT_SIDE, hb.y() - FRAME_TOP + 1, hb.w() + 2 * ULT_SIDE, ULT_H);
    }

    /**
     * 六角形(頂点が上と下)の周の上の点。t = 0 が上の頂点で、時計回りに進み、t = 1 で上の頂点へ戻る(0〜1 の外は丸める)。
     * レベルの六角形の辺を経験値の割合だけ塗るのに使う(純関数)。戻り値は {x, y}。
     */
    public static float[] hexPoint(Rect box, float t) {
        float[][] v = hexVertices(box);
        float u = Math.max(0F, Math.min(1F, t)) * 6F;
        int i = Math.min(5, (int) Math.floor(u));
        float f = u - i;
        float[] a = v[i], b = v[(i + 1) % 6];
        return new float[] {a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f};
    }

    /** 六角形の頂点 6 つ(上から時計回り)。幅 = box の幅、高さ = box の高さ。 */
    public static float[][] hexVertices(Rect box) {
        float cx = box.x() + box.w() / 2F, top = box.y(), bottom = box.y() + box.h(), q = box.h() / 4F;
        float left = box.x(), right = box.x() + box.w();
        return new float[][] {{cx, top}, {right, top + q}, {right, bottom - q}, {cx, bottom}, {left, bottom - q}, {left, top + q}};
    }

    /** 六角形の中の横の範囲(y の行)。{左, 右}。中に入らない行は null。 */
    public static float[] hexSpan(Rect box, float y) {
        float top = box.y(), bottom = box.y() + box.h(), q = box.h() / 4F, half = box.w() / 2F, cx = box.x() + half;
        if (y < top || y > bottom) return null;
        float d = y < top + q ? (y - top) / q : y > bottom - q ? (bottom - y) / q : 1F;
        return new float[] {cx - half * d, cx + half * d};
    }

    /** 状態異常の印 i 番目(左上に横へ並べる。STATUS_MAX を超えたら次の列)。 */
    public static Rect statusIcon(int screenW, int screenH, int i) {
        int perRow = Math.max(1, Math.min(STATUS_MAX, (screenW / 2 - VITALS_X) / STATUS_STEP));
        return new Rect(VITALS_X + (i % perRow) * STATUS_STEP, VITALS_Y + (i / perRow) * STATUS_ROW_H, STATUS_ICON, STATUS_ICON);
    }

    /** 仲間の枠の大きさ(名前 1 行 + 体力の帯)と、並べる数(本人を除く最大 5 人)。 */
    public static final int PARTY_W = 84, PARTY_ROW_H = 18, PARTY_STEP = 20, PARTY_BAR_H = 6, PARTY_ROWS = 5;

    /** 仲間の枠 i 番目(左。状態異常の印 16 個ぶんの段の下から縦に並べる。狭い画面では印が 3 段になる)。幅は画面の 1/5 まで。 */
    public static Rect partyRow(int screenW, int screenH, int i) {
        int w = Math.min(PARTY_W, screenW / 5);
        int top = statusIcon(screenW, screenH, STATUS_MAX * 2 - 1).bottom() + 4;
        return new Rect(VITALS_X, top + i * PARTY_STEP, w, PARTY_ROW_H);
    }

    /** 戦闘不能の案内(画面の中央の上寄り。3 行)。 */
    public static final int DOWNED_W = 200, DOWNED_H = 40;

    public static Rect downed(int screenW, int screenH) {
        int w = Math.min(DOWNED_W, screenW - 16);
        return new Rect((screenW - w) / 2, screenH / 4, w, DOWNED_H);
    }

    /** 馬の枠(乗っている間。左下、ホットバーと利き手でない手の枠の左に収まる幅): 名前とレベル・スタミナの帯・跳ぶ力の帯。 */
    public static final int MOUNT_W = 104, MOUNT_H = 34, OFFHAND_W = 29;

    public static Rect mount(int screenW, int screenH) {
        int w = Math.max(1, Math.min(MOUNT_W, hotbar(screenW, screenH).x() - OFFHAND_W - 2 * MARGIN));
        return new Rect(MARGIN, screenH - MARGIN - MOUNT_H, w, MOUNT_H);
    }

    /** バニラのホットバー(画面の下の中央)。 */
    public static Rect hotbar(int screenW, int screenH) {
        return new Rect(screenW / 2 - HOTBAR_W / 2, screenH - HOTBAR_H, HOTBAR_W, HOTBAR_H);
    }

    /** ホットバーの台の、絵の見えている端(台の絵は両側が透けている)。 */
    public static final int FRAME_EDGE = 6;

    /** ホットバーの台の見えている所。 */
    public static Rect hotbarShown(int screenW, int screenH) {
        Rect hb = hotbar(screenW, screenH);
        return new Rect(hb.x() - FRAME_EDGE, hb.y() - FRAME_TOP, hb.w() + 2 * FRAME_EDGE, FRAME_H);
    }

    /** スキルの枠: ホットバーのすぐ右隣(依頼者の指示 2026-12-24)。右に収まらない狭い画面では、右寄せで体力・レベル・マナの段より上。 */
    public static SkillBar skillBar(int screenW, int screenH) {
        return skillBar(screenW, screenH, 0);
    }

    /** shift = 右隣にある物(左利きの時の、利き手でない手の枠)の分だけ右へ。 */
    public static SkillBar skillBar(int screenW, int screenH, int shift) {
        int n = 5, w = n * SLOT + (n - 2) * SLOT_GAP + ULT_GAP;
        Rect hb = hotbar(screenW, screenH);
        int x = hb.right() + FRAME_EDGE + PLATE + shift, y = screenH - PLATE - SLOT;
        if (x + w + PLATE > screenW) {
            x = screenW - MARGIN - w;
            y = hb.y() - HOTBAR_ROWS_H - MARGIN - SLOT;
        }
        java.util.List<Rect> slots = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) slots.add(new Rect(x + i * (SLOT + SLOT_GAP) + (i == n - 1 ? ULT_GAP - SLOT_GAP : 0), y, SLOT, SLOT));
        return new SkillBar(java.util.List.copyOf(slots));
    }

    /** ミニマップの大きさの上限と下限、下の座標の行の高さ、ボスの帯の幅(重ならないように避ける)。 */
    public static final int MINIMAP = 64, MINIMAP_MIN = 40, MINIMAP_LABEL_H = 12, BOSS_BAR_W = 182;

    /** ミニマップ(右上の正方形)。画面が小さい時は縮める。 */
    public static Rect minimap(int screenW, int screenH) {
        int side = Math.max(MINIMAP_MIN, Math.min(MINIMAP, Math.min(screenH / 4, (screenW - BOSS_BAR_W) / 2 - MARGIN * 2)));
        return new Rect(screenW - MARGIN - 2 - side, MARGIN + 2, side, side);
    }

    /** 所持金の行の幅の上限と高さ。 */
    public static final int WALLET_W = 100, WALLET_H = 11;

    /** 所持金(右上。依頼者の指示 2026-12-24)。ミニマップが出ている時は座標の行の下、無い時は画面の右上の端。ボスの帯にかからない幅。右揃えで描く。 */
    public static Rect wallet(int screenW, int screenH, boolean minimap) {
        int w = Math.max(1, Math.min(WALLET_W, (screenW - BOSS_BAR_W) / 2 - MARGIN));
        int y = minimap ? minimap(screenW, screenH).bottom() + MINIMAP_LABEL_H + 2 : MARGIN;
        return new Rect(screenW - MARGIN - w, y, w, WALLET_H);
    }

    /** スロットの配当の表(台かレバーを見ている間。画面の上の中央。左上の印と右上のミニマップの間)。 */
    public static final int SLOT_PAY_W = 236, SLOT_PAY_H = 74;

    public static Rect slotPay(int screenW, int screenH) {
        int w = Math.max(1, Math.min(SLOT_PAY_W, screenW - 2 * (MINIMAP + MARGIN * 3)));
        return new Rect((screenW - w) / 2, MARGIN, w, SLOT_PAY_H);
    }

    /**
     * カジノの大当たりの字(client/ui/hud/CasinoWinHud。依頼者の指示 2026-11-26「射幸心を煽るように」)。題の字の帯は照準の上、払い戻しの数は照準の下。
     * 上の配当の表(slotPay)にかからない高さ。
     */
    public static final int CASINO_BANNER_TITLE_GAP = 22, CASINO_BANNER_COUNT_GAP = 14;

    public static int casinoBannerTitleY(int screenH) {
        return Math.max(MARGIN + SLOT_PAY_H + 18, screenH / 2 - CASINO_BANNER_TITLE_GAP);
    }

    public static int casinoBannerCountY(int screenH) {
        return Math.max(casinoBannerTitleY(screenH) + 18, screenH / 2 + CASINO_BANNER_COUNT_GAP);
    }

    /** 依頼の追跡。ミニマップが出ている時は、その下の所持金の行の下から。 */
    public static Rect tracker(int screenW, int screenH, boolean minimap) {
        Rect base = tracker(screenW, screenH);
        if (!minimap) return base;
        int y = Math.max(base.y(), wallet(screenW, screenH, true).bottom() + 2);
        return new Rect(base.x(), y, base.w(), Math.max(1, base.bottom() - y));
    }

    /** 依頼の追跡(右。ボスの帯の下から)。幅は画面の 1/3 まで。 */
    public static Rect tracker(int screenW, int screenH) {
        int w = Math.min(TRACKER_W, screenW / 3);
        int bottom = skillBar(screenW, screenH).bounds().y() - MARGIN;
        return new Rect(screenW - MARGIN - w, TRACKER_Y, w, Math.max(1, bottom - TRACKER_Y));
    }

    /**
     * 横に並べるタブの幅(純関数。2026-11-26)。各タブ = 文字の幅 + pad、余りは等しく分けて avail いっぱいに並べる。
     * 足りない時は、文字の幅 + pad のまま(はみ出しは呼ぶ側の文字の切り詰めに任せる)。gap = タブの間。
     */
    public static int[] tabWidths(int[] text, int avail, int gap, int pad) {
        int n = text.length;
        int[] out = new int[n];
        if (n == 0) return out;
        int sum = gap * (n - 1);
        for (int i = 0; i < n; i++) {
            out[i] = text[i] + pad;
            sum += out[i];
        }
        int extra = avail - sum;
        if (extra <= 0) return out;
        for (int i = 0; i < n; i++) out[i] += extra / n + (i < extra % n ? 1 : 0);
        return out;
    }
}
