package io.github.thegrinderski.chatplus.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.thegrinderski.chatplus.ChatAccess;
import io.github.thegrinderski.chatplus.ChatState;
import io.github.thegrinderski.chatplus.StyledChatGraphics;
import io.github.thegrinderski.chatplus.core.ChatSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Umbau des Vanilla-Chats: keine 100er-Grenze mehr, Filter "Nur Spieler", Uhrzeit/Schrift/Farbe,
 * eigene Groessen, Hintergrundfarbe, Verschiebung und Ausblendzeit.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin implements ChatAccess {
	private static final String RENDER = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V";

	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	@Final
	private List<GuiMessage> allMessages;

	@Shadow
	@Final
	private List<GuiMessage.Line> trimmedMessages;

	@Shadow
	private Predicate<GuiMessage> visibleMessageFilter;

	@Shadow
	public abstract boolean isChatFocused();

	@Shadow
	private int getWidth() {
		throw new AssertionError();
	}

	@Shadow
	private double getScale() {
		throw new AssertionError();
	}

	@Override
	public List<GuiMessage> grinderschat$allMessages() {
		return allMessages;
	}

	@Override
	public List<GuiMessage.Line> grinderschat$lines() {
		return trimmedMessages;
	}

	// ---------------------------------------------------------------- unendlicher Verlauf

	@ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue", "addRecentChat"}, constant = @Constant(intValue = 100))
	private int grinderschat$unlimited(int original) {
		return Integer.MAX_VALUE;
	}

	// ---------------------------------------------------------------- Einordnen, Filter, Aussehen

	@Inject(method = "addMessage", at = @At("HEAD"))
	private void grinderschat$classify(Component contents, MessageSignature signature, GuiMessageSource source, GuiMessageTag tag, CallbackInfo ci) {
		ChatState.get().onIncoming(contents, source, tag);
	}

	@Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"), cancellable = true)
	private void grinderschat$filter(GuiMessage message, CallbackInfo ci) {
		if (!ChatState.get().isVisible(message)) {
			ci.cancel();
		}
	}

	@Redirect(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
	private List<FormattedCharSequence> grinderschat$split(GuiMessage message, Font font, int maxWidth) {
		return ChatState.get().splitLines(message, font, maxWidth);
	}

	/**
	 * Vanilla baut die Zeilen mit addFirst neu auf; bei sehr langem Verlauf waere das quadratisch langsam.
	 * Hier dasselbe Ergebnis in einem Durchgang, mit Filter und eigener Darstellung.
	 */
	@Inject(method = "refreshTrimmedMessages", at = @At("HEAD"), cancellable = true)
	private void grinderschat$refresh(CallbackInfo ci) {
		ci.cancel();
		ChatState state = ChatState.get();
		int maxWidth = Mth.floor(getWidth() / getScale());
		Font font = minecraft.font;
		List<GuiMessage.Line> out = new ArrayList<>(Math.max(16, allMessages.size()));
		for (GuiMessage m : allMessages) {
			if (!visibleMessageFilter.test(m) || !state.isVisible(m)) {
				continue;
			}
			List<FormattedCharSequence> lines = state.splitLines(m, font, maxWidth);
			for (int i = lines.size() - 1; i >= 0; i--) {
				out.add(new GuiMessage.Line(m, lines.get(i), i == lines.size() - 1));
			}
		}
		trimmedMessages.clear();
		trimmedMessages.addAll(out);
	}

	@Inject(method = "clearMessages", at = @At("TAIL"))
	private void grinderschat$cleared(boolean history, CallbackInfo ci) {
		ChatState.get().onCleared();
	}

	// ---------------------------------------------------------------- Groessen

	@Inject(method = "getWidth()I", at = @At("HEAD"), cancellable = true)
	private void grinderschat$width(CallbackInfoReturnable<Integer> cir) {
		cir.setReturnValue(ChatState.get().chatWidth(minecraft.getWindow().getGuiScaledWidth()));
	}

	@Inject(method = "getHeight()I", at = @At("HEAD"), cancellable = true)
	private void grinderschat$height(CallbackInfoReturnable<Integer> cir) {
		cir.setReturnValue(ChatState.get().chatHeight(isChatFocused()));
	}

	@Inject(method = "getScale", at = @At("HEAD"), cancellable = true)
	private void grinderschat$scale(CallbackInfoReturnable<Double> cir) {
		cir.setReturnValue(ChatState.get().chatScale());
	}

	@Inject(method = "getLineHeight", at = @At("HEAD"), cancellable = true)
	private void grinderschat$lineHeight(CallbackInfoReturnable<Integer> cir) {
		cir.setReturnValue(ChatState.get().lineHeight());
	}

	// ---------------------------------------------------------------- Zeichnen

	@ModifyVariable(method = RENDER, at = @At("HEAD"), argsOnly = true)
	private ChatComponent.ChatGraphicsAccess grinderschat$wrap(ChatComponent.ChatGraphicsAccess graphics) {
		ChatSettings s = ChatState.get().settings();
		return new StyledChatGraphics(graphics, s.backgroundColor, s.offsetX, s.offsetY);
	}

	/** 1. Optionsabfrage: Chat-Deckkraft (Schrift) */
	@ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 0))
	private Object grinderschat$textOpacity(Object original) {
		return ChatState.get().vanillaTextOpacity();
	}

	/** 2. Optionsabfrage: Hintergrund-Deckkraft */
	@ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 1))
	private Object grinderschat$backgroundOpacity(Object original) {
		return ChatState.get().backgroundOpacity();
	}

	/** 3. Optionsabfrage: Zeilenabstand */
	@ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 2))
	private Object grinderschat$lineSpacing(Object original) {
		return ChatState.get().lineSpacing();
	}

	@Redirect(method = RENDER, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/ChatComponent$AlphaCalculator;timeBased(I)Lnet/minecraft/client/gui/components/ChatComponent$AlphaCalculator;"))
	private ChatComponent.AlphaCalculator grinderschat$fade(int ticks) {
		return line -> ChatState.get().alpha(ticks, line.addedTime());
	}
}
