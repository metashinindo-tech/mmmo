package com.mmmo.client.mixin;

import com.mmmo.client.ui.ChatPaper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

/** チャットを墨の紙の色と専用の書体に(依頼者の選び 2026-12-24)。折り返し・押せる字の判定も同じ書体で測る。下の段(体力・馬の札)に掛からない高さへ上げる。 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {

    @Redirect(method = {"render", "getTagIconLeft", "addMessageToDisplayQueue", "getClickedComponentStyleAt"}, require = 0,
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;font:Lnet/minecraft/client/gui/Font;", opcode = Opcodes.GETFIELD))
    private Font mmmo$font(Minecraft mc) {
        return ChatPaper.font(mc.font);
    }

    /** 行の後ろの地。 */
    @Redirect(method = "render", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V", ordinal = 0))
    private void mmmo$ground(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        ChatPaper.ground(g, x0, y0, x1, y1, color);
    }

    @ModifyConstant(method = "render", constant = @Constant(intValue = 40), require = 0)
    private int mmmo$bottom(int v) {
        return v + ChatPaper.raise();
    }

    @ModifyConstant(method = "screenToChatY", constant = @Constant(doubleValue = 40.0), require = 0)
    private double mmmo$bottomClick(double v) {
        return v + ChatPaper.raise();
    }
}
