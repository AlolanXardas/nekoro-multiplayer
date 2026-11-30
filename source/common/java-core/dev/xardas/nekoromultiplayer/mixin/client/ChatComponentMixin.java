package dev.xardas.nekoromultiplayer.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoromultiplayer.client.ChatTime;

/** The time and the sender's head before each new chat message. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("HEAD"), argsOnly = true)
    private Component nekoromultiplayer$time(Component message, Component same, MessageSignature signature, GuiMessageTag tag) {
        return ChatTime.prefix(message, signature != null);
    }

    @WrapOperation(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At(value = "NEW", target = "net/minecraft/client/GuiMessage"))
    private GuiMessage nekoromultiplayer$rememberHead(int addedTime, Component content, MessageSignature signature, GuiMessageTag tag,
            Operation<GuiMessage> original) {
        GuiMessage message = original.call(addedTime, content, signature, tag);
        ChatTime.messageCreated(message);
        return message;
    }

    @Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"))
    private void nekoromultiplayer$startLines(GuiMessage message, CallbackInfo ci) {
        ChatTime.startLines(message);
    }

    @WrapOperation(method = "addMessageToDisplayQueue", at = @At(value = "NEW", target = "net/minecraft/client/GuiMessage$Line"))
    private GuiMessage.Line nekoromultiplayer$lineHead(int addedTime, FormattedCharSequence content, GuiMessageTag tag, boolean endOfEntry,
            Operation<GuiMessage.Line> original) {
        GuiMessage.Line line = original.call(addedTime, content, tag, endOfEntry);
        ChatTime.lineCreated(line);
        return line;
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I"))
    private int nekoromultiplayer$drawHead(GuiGraphics graphics, Font font, FormattedCharSequence text, int x, int y, int color,
            Operation<Integer> original, @Local GuiMessage.Line line) {
        int result = original.call(graphics, font, text, x, y, color);
        ChatTime.renderHead(graphics, line, y, color);
        return result;
    }
}
