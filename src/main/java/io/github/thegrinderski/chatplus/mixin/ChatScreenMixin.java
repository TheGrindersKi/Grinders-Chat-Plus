package io.github.thegrinderski.chatplus.mixin;

import io.github.thegrinderski.chatplus.ChatState;
import io.github.thegrinderski.chatplus.ui.SettingsScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Im offenen Chat oben rechts: Filter-Knopf (Alle / Nur Spieler) und Zahnrad fuer die Einstellungen. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {
	protected ChatScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void grinderschat$buttons(CallbackInfo ci) {
		if (!ChatState.get().settings().filterButton) {
			return;
		}
		int w = 96;
		addRenderableWidget(Button.builder(filterLabel(), b -> {
			ChatState.get().toggleFilter();
			b.setMessage(filterLabel());
		}).bounds(this.width - w - 26, 4, w, 16)
				.tooltip(Tooltip.create(Component.translatable("grinderschat.chat.filter.tooltip")))
				.build());
		addRenderableWidget(Button.builder(Component.translatable("grinderschat.chat.settings"),
				b -> this.minecraft.gui.setScreen(new SettingsScreen(null)))
				.bounds(this.width - 24, 4, 20, 16)
				.tooltip(Tooltip.create(Component.translatable("grinderschat.settings.title")))
				.build());
	}

	private static Component filterLabel() {
		return Component.translatable(ChatState.get().settings().onlyPlayers ? "grinderschat.chat.filter.players" : "grinderschat.chat.filter.all");
	}
}
