package com.mmmo.client.mixin;

import com.mmmo.client.ui.ChatPaper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** チャットを打つ欄を生成りの紙に(依頼者の選び 2026-12-24)。 */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {

    @Shadow
    protected EditBox input;

    @Redirect(method = "init", require = 0, at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;fontFilterFishy:Lnet/minecraft/client/gui/Font;", opcode = Opcodes.GETFIELD))
    private Font mmmo$font(Minecraft mc) {
        return ChatPaper.font(mc.fontFilterFishy);
    }

    @Inject(method = "init", at = @At("TAIL"), require = 0)
    private void mmmo$ink(CallbackInfo ci) {
        ChatPaper.ink(input);
    }

    @Redirect(method = "render", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V", ordinal = 0))
    private void mmmo$paper(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        ChatPaper.input(g, x0, y0, x1, y1, color);
    }
}
