package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.TelegraphPayload;
import com.mmmo.mob.fx.Telegraphs;
import com.mmmo.mob.kinds.MeadowSlime;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 予兆の印の統一(依頼者の指示 2026-12-10「スライムの攻撃が赤いモヤで表示されてるのを他の攻撃のエフェクトと統一して」)。
 * 赤い粒の輪(Moves.marker)をやめ、他の技と同じ赤いエリア(Telegraphs)で出す。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TelegraphUnifyGameTests {

    /** スライムの押し潰しの溜めは、相手を追う赤いエリア(動く印・半径 2.5)で出る。止まった印は 1 回で決めた長さ。印の形は通信で崩れない。 */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void slimeSlamUsesTelegraph(GameTestHelper helper) {
        MeadowSlime slime = helper.spawn(ModEntityTypes.MEADOW_SLIME.get(), 2.5F, 2F, 2.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 2.5F, 2F, 6.5F);
        int[] tracked = {0};
        helper.runAfterDelay(2, () -> {
            slime.forceTarget(golem);
            T.check(slime.moveGoal().force("slam"), "押し潰しが無い");
        });
        helper.onEachTick(() -> {
            TelegraphPayload p = Telegraphs.lastOf(slime.getId());
            if (p != null && p.elapsed() >= 0 && p.area().shape() == Area.Shape.CIRCLE && Math.abs(p.area().a() - 2.5 * slime.sizeScale()) < 1e-3) tracked[0]++;
        });
        helper.runAfterDelay(40, () -> {
            T.check(tracked[0] > 0, "押し潰しの溜めに赤いエリアの印が出ない");
            Moves.marker(slime, slime.position(), 1.5, 10);
            TelegraphPayload s = Telegraphs.lastOf(slime.getId());
            T.check(s != null && s.elapsed() == -1 && s.ticks() == 10 && Math.abs(s.area().a() - 1.5 * slime.sizeScale()) < 1e-3, "止まった印: " + s);
            TelegraphPayload t = new TelegraphPayload(7, Area.circle(slime.position(), 2.0), 16, 5);
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
            TelegraphPayload.CODEC.encode(buf, t);
            TelegraphPayload back = TelegraphPayload.CODEC.decode(buf);
            T.check(back.elapsed() == 5 && back.ticks() == 16 && back.owner() == 7, "通信で崩れた: " + back);
            helper.succeed();
        });
    }
}
