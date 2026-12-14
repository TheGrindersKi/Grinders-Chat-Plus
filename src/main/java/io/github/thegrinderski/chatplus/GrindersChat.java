package io.github.thegrinderski.chatplus;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.github.thegrinderski.chatplus.ui.SettingsScreen;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-Einstiegspunkt. Die Mod laeuft nur auf dem Client; Befehle /chatplus werden nicht an den
 * Server geschickt.
 */
public final class GrindersChat implements ClientModInitializer {
	public static final String MOD_ID = "grinderschat";
	public static final Logger LOGGER = LoggerFactory.getLogger("GrindersChat");

	private static KeyMapping menuKey;
	private static KeyMapping filterKey;

	public static KeyMapping menuKey() {
		return menuKey;
	}

	public static KeyMapping filterKey() {
		return filterKey;
	}

	@Override
	public void onInitializeClient() {
		ChatState state = ChatState.get();
		state.loadSettings();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.grinderschat.menu", InputConstants.KEY_U, category));
		filterKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.grinderschat.filter", InputConstants.KEY_I, category));

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (menuKey.consumeClick()) {
				mc.gui.setScreen(new SettingsScreen(null));
			}
			while (filterKey.consumeClick()) {
				state.toggleFilter();
			}
			if (state.consumeOpenSettings()) {
				mc.gui.setScreen(new SettingsScreen(null));
			}
			state.tick(mc);
		});

		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> state.onJoin(handler, mc));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> state.onDisconnect());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> state.flushAndWait());

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
				ClientCommands.literal("chatplus")
						.executes(ctx -> {
							// erst im naechsten Tick oeffnen, sonst schliesst der Chat das Fenster gleich wieder
							state.requestOpenSettings();
							return 1;
						})
						.then(ClientCommands.literal("filter")
								.executes(ctx -> {
									state.toggleFilter();
									return 1;
								})
								.then(ClientCommands.argument("an_aus", StringArgumentType.word())
										.suggests((c, b) -> b.suggest("an").suggest("aus").buildFuture())
										.executes(ctx -> {
											state.setFilter(onOff(ctx));
											return 1;
										})))
						.then(ClientCommands.literal("protokoll")
								.executes(ctx -> {
									setLog(ctx, !state.settings().debugLog);
									return 1;
								})
								.then(ClientCommands.argument("an_aus", StringArgumentType.word())
										.suggests((c, b) -> b.suggest("an").suggest("aus").buildFuture())
										.executes(ctx -> {
											setLog(ctx, onOff(ctx));
											return 1;
										})))
						.then(ClientCommands.literal("verlauf")
								.then(ClientCommands.literal("leeren")
										.executes(ctx -> {
											state.deleteHistory();
											ctx.getSource().getClient().gui.hud.getChat().clearMessages(false);
											reply(ctx, Component.translatable("grinderschat.msg.history_deleted"));
											return 1;
										})))
						.then(ClientCommands.literal("neuladen")
								.executes(ctx -> {
									state.loadSettings();
									state.rescaleNow();
									reply(ctx, Component.translatable("grinderschat.msg.reloaded"));
									return 1;
								}))));

		LOGGER.info("Grinders Chat Plus geladen");
	}

	private static boolean onOff(CommandContext<FabricClientCommandSource> ctx) {
		String v = StringArgumentType.getString(ctx, "an_aus").toLowerCase(Locale.ROOT);
		return v.equals("an") || v.equals("on") || v.equals("ein") || v.equals("1") || v.equals("true");
	}

	private static void setLog(CommandContext<FabricClientCommandSource> ctx, boolean on) {
		ChatState state = ChatState.get();
		state.settings().debugLog = on;
		state.saveSettings();
		reply(ctx, Component.translatable(on ? "grinderschat.msg.log_on" : "grinderschat.msg.log_off",
				state.logFile().toAbsolutePath().toString()));
	}

	private static void reply(CommandContext<FabricClientCommandSource> ctx, Component text) {
		ctx.getSource().sendFeedback(Component.literal("[Chat+] ").withStyle(ChatFormatting.AQUA)
				.append(text.copy().withStyle(ChatFormatting.GRAY)));
	}
}
