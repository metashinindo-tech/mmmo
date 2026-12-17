package com.mmmo.client.mixin;

import com.mmmo.mount.MountEntity;
import com.mmmo.mount.MountRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * 騎獣を動かした時のサーバーの確かめ(handleMoveVehicle)で、騎獣だけ「動きが合わない」の幅を広げる(依頼者の報告 2026-11-27「1 マスの段差に馬が引っかかる」)。
 * 依頼者のログ: 段差の所で、乗り手のクライアントは上がって進むのにサーバーの動かし直しが前へ進めず、毎刻み「moved wrongly」で元へ戻されていた(主催の人も)。
 * 幅を広げても、行き先がブロックに埋まる時は今まで通り戻す(バニラの続きの判じ)。比べる値は 2 乗(縦は元から見ない)。
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class MountMoveMixin {

    @Shadow
    public ServerPlayer player;

    /** 0.0625 の 2 つ目(1 つ目と 3 つ目は箱を縮める幅)。 */
    @ModifyConstant(method = "handleMoveVehicle", constant = @Constant(doubleValue = 0.0625, ordinal = 1))
    private double mmmo$mountTolerance(double value) {
        return player.getRootVehicle() instanceof MountEntity ? MountRules.MOVE_TOLERANCE_SQR : value;
    }
}
