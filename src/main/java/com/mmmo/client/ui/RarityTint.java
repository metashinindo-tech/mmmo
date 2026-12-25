package com.mmmo.client.ui;

import com.mmmo.Mmmo;
import com.mmmo.loot.Gear;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * 装備のレア度の印: 枠の左上の小さな菱形を、レア度の色で塗る(依頼者の指示 2026-11-28「小さい菱形一つの中にそのレアの色入れて、背景色廃止で」)。
 * 前の「装備の枠の後ろのレア度の色の丸」(2026-11-24)は廃止。ノーマル・未鑑定には付けない(Gear.slotTint が 0)。
 * 物の飾り(IItemDecorator。ClientSetup で装備の全部に登録)なので、持ち物・ホットバー・店・倉庫など、物を描く枠の全部に出る。
 * 場所は左上(依頼者の指示 2026-12-24。右下は耐久のゲージと数の文字、右上は斜めに持つ武器の先が来る)。
 * あわせて、持ち物(E)の「並べ替え」のボタンもここに置く。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class RarityTint {

    private RarityTint() {}

    /** 持ち物(E)の「並べ替え」のボタン(依頼者の指示 2026-11-24。持ち物の 27 枚の見出しの行の右。判定はサーバー: loot/InventorySort)。 */
    private static MmmoButton sortButton;
    private static final int SORT_H = 11;

    @SubscribeEvent
    public static void onInit(net.neoforged.neoforge.client.event.ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen)) return;
        net.minecraft.network.chat.Component label = net.minecraft.network.chat.Component.translatable("mmmo.inventory.sort");
        int w = Minecraft.getInstance().font.width(label) + 8;
        sortButton = new MmmoButton(0, 0, w, SORT_H, label,
                () -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(com.mmmo.loot.InventorySortPayload.INSTANCE));
        place(screen);
        event.addListener(sortButton);
    }

    /** レシピ本を開くと画面がずれるので、毎回置き直す。 */
    @SubscribeEvent
    public static void onRenderPre(net.neoforged.neoforge.client.event.ScreenEvent.Render.Pre event) {
        if (event.getScreen() instanceof InventoryScreen screen && sortButton != null) place(screen);
    }

    private static void place(InventoryScreen screen) {
        sortButton.setX(screen.getGuiLeft() + 169 - sortButton.getWidth());
        sortButton.setY(screen.getGuiTop() + 71);
    }

    /** 菱形の形(5 × 5。# = 縁、o = レア度の色、h = 光)。枠の左上(x, y)に描く(依頼者の指示 2026-12-24。前は右上)。 */
    private static final String[] SHAPE = {"..#..", ".#h#.", "#ooo#", ".#o#.", "..#.."};
    private static final int EDGE = 0xFF1E141E, LIGHT = 0xFFFFFFFF;

    /** 物の飾り: 装備の枠の左上に、レア度の色の菱形。 */
    public static final net.neoforged.neoforge.client.IItemDecorator DIAMOND = (g, font, stack, x, y) -> {
        int c = Gear.slotTint(stack);
        if (c == 0) return false;
        int col = 0xFF000000 | c & 0xFFFFFF;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        for (int r = 0; r < SHAPE.length; r++)
            for (int k = 0; k < SHAPE[r].length(); k++) {
                char ch = SHAPE[r].charAt(k);
                if (ch == '.') continue;
                int px = x + k, py = y + r;
                g.fill(px, py, px + 1, py + 1, ch == '#' ? EDGE : ch == 'h' ? mixWhite(col) : col);
            }
        g.pose().popPose();
        return false;
    };

    private static int mixWhite(int argb) {
        int r = ((argb >> 16 & 255) + 255) / 2, gg = ((argb >> 8 & 255) + 255) / 2, b = ((argb & 255) + 255) / 2;
        return 0xFF000000 | r << 16 | gg << 8 | b;
    }
}
