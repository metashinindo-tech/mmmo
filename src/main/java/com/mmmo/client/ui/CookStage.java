package com.mmmo.client.ui;

import com.mmmo.Mmmo;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.CraftStationBlock;
import com.mmmo.craft.diegesis.CookStations;
import com.mmmo.craft.forge.AlchGame;
import com.mmmo.craft.forge.ForgeGame;
import com.mmmo.craft.forge.JewelGame;
import com.mmmo.craft.forge.ForgeResultPayload;
import com.mmmo.craft.forge.ForgeStartPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 料理・調合・鍛冶・細工の回を Diegesis の場面(client/diegesis/CookBehavior・AlchBehavior・ForgeBehavior・JewelBehavior)へ渡す受け皿(Diegesis のクラスは読まない)。
 * 始まりの合図を受けたら、見ている台をもう一度使って場面へ入る。場面が {@link #WAIT_TICKS} の間に受け取らなければ今まで通りの画面(CookScreen・AlchScreen・ForgeScreen・JewelScreen)で遊ぶ
 * (サーバーに Diegesis が無い・台から離れている・他の人が使っている時)。2026-12-12(調合も同日)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class CookStage {

    /** 場面が開くのを待つ長さ(tick)。 */
    public static final int WAIT_TICKS = 20;

    /** 場面の側(結果を受ける)。 */
    public interface Sink {
        int session();

        void result(ForgeResultPayload p);
    }

    private static ForgeStartPayload pending;
    private static int age;
    private static Sink current;

    private CookStage() {}

    /** 始まりの合図を預かる。 */
    public static void expect(ForgeStartPayload p) {
        pending = p;
        age = 0;
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);   // 生産盤を閉じる(画面が開いていると場面は入らない)
        // 台を見たまま生産盤を開いたので、その台をもう一度使って場面へ入る(場面は手元の使用からしか開かない)
        if (mc.player != null && mc.gameMode != null && mc.level != null && mc.hitResult instanceof BlockHitResult hit
                && mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof CraftStationBlock b && b.line() == line(p)) {
            CookStations.clientWants = true;
            try {
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
            } finally {
                CookStations.clientWants = false;
            }
        } else {
            age = WAIT_TICKS;   // 台を見ていない(コマンドで開いた生産盤など): すぐ 2D の画面へ
        }
    }

    /** 回の系統(料理・調合)。 */
    private static CraftLine line(ForgeStartPayload p) {
        if (p.kind() == ForgeGame.METAL || p.kind() == ForgeGame.WOOD) return CraftLine.SMITH;
        if (p.kind() == JewelGame.JEWEL) return CraftLine.JEWEL;
        return p.kind() == AlchGame.ALCH ? CraftLine.ALCHEMY : CraftLine.COOKING;
    }

    /** 場面が預かりを受け取る(その系統でなければ・無ければ null)。 */
    public static ForgeStartPayload take(Sink sink, CraftLine want) {
        ForgeStartPayload p = pending;
        if (p != null && line(p) == want) {
            pending = null;
            current = sink;
        }
        return p;
    }

    /** 場面が閉じた。 */
    public static void release(Sink sink) {
        if (current == sink) current = null;
    }

    public static void result(ForgeResultPayload p) {
        if (current != null && current.session() == p.session()) current.result(p);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (pending != null && ++age > WAIT_TICKS) {
            ForgeStartPayload p = pending;
            pending = null;
            if (p.kind() == AlchGame.ALCH) AlchScreen.open(p);
            else if (p.kind() == JewelGame.JEWEL) JewelScreen.open(p);
            else if (p.kind() == ForgeGame.METAL || p.kind() == ForgeGame.WOOD) ForgeScreen.openFlat(p);
            else CookScreen.open(p);
        }
    }
}
