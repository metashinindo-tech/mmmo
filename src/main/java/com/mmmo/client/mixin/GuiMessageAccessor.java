package com.mmmo.client.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 画面の下の短い知らせ(動作の欄)の文を読む(幅を測って、チャットと重なるかを見る: ui/ChatPaper)。 */
@Mixin(Gui.class)
public interface GuiMessageAccessor {

    @Accessor("overlayMessageString")
    Component mmmo$overlayMessage();
}
