package io.github.thegrinderski.chatplus.gametest;

import io.github.thegrinderski.chatplus.ChatAccess;
import io.github.thegrinderski.chatplus.ChatState;
import io.github.thegrinderski.chatplus.GrindersChat;
import io.github.thegrinderski.chatplus.core.Category;
import io.github.thegrinderski.chatplus.core.ChatSettings;
import io.github.thegrinderski.chatplus.core.FontChoice;
import io.github.thegrinderski.chatplus.core.HistoryFile;
import io.github.thegrinderski.chatplus.ui.SettingsScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;

/**
 * Ende-zu-Ende-Test im echten Spiel: echte Nachrichten vom Server (say, msg, tellraw) und eigener
 * Chat, Einordnung, Filter, unendlicher Verlauf, Speichern/Laden, Protokoll, Menue und Aussehen.
 */
@SuppressWarnings("UnstableApiUsage")
public class ChatPlusClientGameTest implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			mc.options.guiScale().set(2);
			// das Testfenster hat keinen Fokus: sonst oeffnet sich staendig das Pausemenue
			mc.options.pauseOnLostFocus = false;
		});
		context.runOnClient(mc -> {
			mc.options.languageCode = "de_de";
			mc.getLanguageManager().setSelected("de_de");
			mc.reloadResourcePacks();
		});
		context.waitTicks(2);
		context.waitFor(mc -> mc.gui.overlay() == null, 1200);
		context.getInput().resizeWindow(1280, 720);

		// Testeinstellungen: Protokoll an, sonst Standard
		context.runOnClient(mc -> {
			ChatState.get().resetSettings();
			ChatState.get().settings().debugLog = true;
			ChatState.get().saveSettings();
		});

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule doDaylightCycle false");
			server.runCommand("time set noon");
			context.waitTicks(20);
			String me = context.computeOnClient(mc -> mc.getConnection().getLocalGameProfile().name());
			GrindersChat.LOGGER.info("GAMETEST Spielername: {}", me);

			// 1) Echte Nachrichten ueber den Server und den eigenen Chat
			context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
			server.runCommand("tellraw @a {\"text\":\"Lumaxia » Willkommen auf dem Server!\",\"color\":\"gold\"}");
			server.runCommand("tellraw @a {\"text\":\"→ Schreibe als Erster: Diamantschwert\",\"color\":\"aqua\"}");
			server.runCommand("say Serveransage per /say");
			server.runCommand("msg @a Geheime Testnachricht");
			context.waitTicks(5);
			context.runOnClient(mc -> mc.player.connection.sendChat("Hallo aus dem Test"));
			context.waitTicks(10);
			// typische Server-Formate als Systemnachricht (wie bei Lumaxia)
			context.runOnClient(mc -> {
				ChatComponent chat = mc.gui.hud.getChat();
				chat.addServerSystemMessage(Component.literal("[Steve -> mir] kommst du mit?").withStyle(ChatFormatting.LIGHT_PURPLE));
				chat.addServerSystemMessage(Component.literal("[Admin] " + me + " » meine Nachricht im Serverformat"));
				chat.addServerSystemMessage(Component.literal("Entziffere · 60 Sekunden · 1–5 Kristalle").withStyle(ChatFormatting.YELLOW));
				chat.addPlayerMessage(Component.literal("<Steve> hallo zusammen, schaut euch die neue Farm an"), null, null);
				chat.addPlayerMessage(Component.literal("<Alex> sehr lange Nachricht, damit man sieht, wie der Chat umbricht und die Uhrzeit nur vor der ersten Zeile steht."), null, null);
			});
			context.waitTicks(5);

			String kinds = context.computeOnClient(ChatPlusClientGameTest::describe);
			GrindersChat.LOGGER.info("GAMETEST Einordnung:\n{}", kinds);
			check(kinds.contains("SERVER  | Lumaxia » Willkommen"), "Serveransage nicht als SERVER erkannt");
			check(kinds.contains("SERVER  | → Schreibe als Erster"), "Chatspiel nicht als SERVER erkannt");
			check(kinds.contains("PRIVATE | ") && kinds.contains("Geheime Testnachricht"), "/msg nicht als PRIVATE erkannt");
			check(lineOf(kinds, "Hallo aus dem Test").startsWith("OWN"), "eigene Nachricht nicht als OWN erkannt");
			check(lineOf(kinds, "kommst du mit").startsWith("PRIVATE"), "[Steve -> mir] nicht als PRIVATE erkannt");
			check(lineOf(kinds, "meine Nachricht im Serverformat").startsWith("OWN"), "eigene Nachricht im Serverformat nicht erkannt");
			check(lineOf(kinds, "hallo zusammen").startsWith("PLAYER"), "Spielerchat nicht als PLAYER erkannt");
			check(lineOf(kinds, "Serveransage per /say").startsWith("SERVER"), "/say vom Server nicht als SERVER erkannt");

			// 2) Offener Chat mit Uhrzeit (Standard: an, mit Sekunden)
			context.setScreen(() -> new ChatScreen("", false));
			context.waitTicks(5);
			context.takeScreenshot("01-chat-alle");
			String firstLine = context.computeOnClient(mc -> ChatState.get().decorate(((ChatAccess) mc.gui.hud.getChat()).grinderschat$allMessages().get(0)).getString());
			GrindersChat.LOGGER.info("GAMETEST erste Zeile: {}", firstLine);
			check(firstLine.matches("^\\[\\d{2}:\\d{2}:\\d{2}\\] .*"), "Uhrzeit mit Sekunden fehlt: " + firstLine);

			// 3) Filter ueber den Knopf im Chat
			context.clickScreenButton("grinderschat.chat.filter.all");
			context.waitTicks(5);
			context.takeScreenshot("02-chat-nur-spieler");
			String visible = context.computeOnClient(ChatPlusClientGameTest::visibleText);
			GrindersChat.LOGGER.info("GAMETEST sichtbar mit Filter:\n{}", visible);
			check(context.computeOnClient(mc -> ChatState.get().settings().onlyPlayers), "Filter ist nicht an");
			check(!visible.contains("Lumaxia » Willkommen"), "Serveransage trotz Filter sichtbar");
			check(!visible.contains("Schreibe als Erster"), "Chatspiel trotz Filter sichtbar");
			check(visible.contains("Geheime Testnachricht"), "/msg mit Filter nicht sichtbar");
			check(visible.contains("hallo zusammen"), "Spielerchat mit Filter nicht sichtbar");
			check(visible.contains("Hallo aus dem Test"), "eigene Nachricht mit Filter nicht sichtbar");
			context.clickScreenButton("grinderschat.chat.filter.players");
			context.waitTicks(3);
			check(context.computeOnClient(ChatPlusClientGameTest::visibleText).contains("Lumaxia » Willkommen"),
					"nach Filter aus fehlen Servernachrichten");
			context.setScreen(() -> null);

			// 4) Unendlicher Verlauf: 400 weitere Nachrichten, nichts geht verloren
			context.runOnClient(mc -> {
				for (int i = 1; i <= 400; i++) {
					mc.gui.hud.getChat().addServerSystemMessage(Component.literal("Testzeile " + i));
				}
				for (int i = 1; i <= 150; i++) {
					mc.gui.hud.getChat().addRecentChat("eingabe " + i);
				}
			});
			int total = context.computeOnClient(mc -> ((ChatAccess) mc.gui.hud.getChat()).grinderschat$allMessages().size());
			int lines = context.computeOnClient(mc -> ((ChatAccess) mc.gui.hud.getChat()).grinderschat$lines().size());
			int recent = context.computeOnClient(mc -> mc.gui.hud.getChat().getRecentChat().size());
			GrindersChat.LOGGER.info("GAMETEST Verlauf: {} Nachrichten, {} Zeilen, {} Eingaben", total, lines, recent);
			check(total >= 410, "Verlauf begrenzt: nur " + total + " Nachrichten");
			check(lines >= 410, "Zeilen begrenzt: nur " + lines);
			check(recent >= 150, "Eingabeverlauf begrenzt: nur " + recent);
			String oldest = context.computeOnClient(mc -> {
				List<GuiMessage> all = ((ChatAccess) mc.gui.hud.getChat()).grinderschat$allMessages();
				return all.get(all.size() - 1).content().getString();
			});
			check(oldest.contains("Lumaxia"), "aelteste Nachricht ging verloren: " + oldest);

			// ganz nach oben scrollen: die ersten Nachrichten sind noch da
			context.setScreen(() -> new ChatScreen("", false));
			context.waitTicks(3);
			context.runOnClient(mc -> mc.gui.hud.getChat().scrollChat(100000));
			context.waitTicks(3);
			context.takeScreenshot("03-chat-ganz-oben");
			context.setScreen(() -> null);

			// 5) Einstellungsmenue: alle Reiter (Maus aus dem Bild, damit keine Tooltips stoeren)
			context.getInput().setCursorPos(2, 2);
			for (SettingsScreen.Tab t : SettingsScreen.Tab.values()) {
				SettingsScreen.openTab(t);
				context.setScreen(() -> new SettingsScreen(null));
				context.waitTicks(5);
				context.takeScreenshot("04-menue-" + (t.ordinal() + 1) + "-" + t.name().toLowerCase());
			}
			context.setScreen(() -> null);

			// 6) Aussehen aendern und pruefen, dass es gespeichert wird
			context.runOnClient(mc -> {
				ChatSettings s = ChatState.get().settings();
				s.backgroundColor = 0x1B2430;
				s.backgroundOpacity = 85;
				s.textColor = 0xE8F0FF;
				s.font = FontChoice.FIRA_SANS.id;
				s.textScale = 130;
				s.width = 420;
				s.heightFocused = 240;
				s.offsetX = 10;
				s.offsetY = 20;
				s.timestampColor = 0x55C2F0;
				s.privateColor = 0xFF88CC;
				ChatState.get().saveSettings();
				ChatState.get().rescaleNow();
			});
			context.setScreen(() -> new ChatScreen("", false));
			context.waitTicks(5);
			context.takeScreenshot("05-chat-eigener-stil");
			context.setScreen(() -> null);
			context.runOnClient(mc -> mc.gui.hud.getChat().addServerSystemMessage(Component.literal("Neue Nachricht im Spiel (HUD)")));
			context.waitTicks(5);
			context.takeScreenshot("06-hud-eigener-stil");
			SettingsScreen.openTab(SettingsScreen.Tab.LOOK);
			context.setScreen(() -> new SettingsScreen(null));
			context.waitTicks(5);
			context.takeScreenshot("07-menue-mit-vorschau");
			context.setScreen(() -> null);
			check(context.computeOnClient(mc -> {
				try {
					return ChatSettings.load(ChatState.get().settingsFile()).backgroundColor;
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
			}) == 0x1B2430, "Einstellungen wurden nicht gespeichert");

			// weitere Schriftarten zum Ansehen
			for (FontChoice f : new FontChoice[] {FontChoice.DEJAVU_SANS, FontChoice.COMIC_RELIEF, FontChoice.ANONYMOUS_PRO, FontChoice.UNIFORM}) {
				context.runOnClient(mc -> {
					ChatState.get().settings().font = f.id;
					ChatState.get().rescaleNow();
				});
				context.setScreen(() -> new ChatScreen("", false));
				context.waitTicks(4);
				context.takeScreenshot("08-schrift-" + f.name().toLowerCase());
				context.setScreen(() -> null);
			}

			// 7) Gespeicherter Verlauf und Protokoll
			context.runOnClient(mc -> ChatState.get().flushAndWait());
			Path historyFile = context.computeOnClient(mc -> ChatState.get().historyFile());
			Path logFile = context.computeOnClient(mc -> ChatState.get().logFile());
			check(Files.exists(historyFile), "Verlaufsdatei fehlt: " + historyFile);
			check(Files.exists(logFile), "Protokoll fehlt: " + logFile);
			List<HistoryFile.Entry> saved = context.computeOnClient(mc -> {
				try {
					return HistoryFile.read(historyFile, 0);
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
			});
			GrindersChat.LOGGER.info("GAMETEST gespeichert: {} Eintraege in {}", saved.size(), historyFile);
			check(saved.size() >= 410, "zu wenig gespeichert: " + saved.size());
			try {
				List<String> log = Files.readAllLines(logFile);
				GrindersChat.LOGGER.info("GAMETEST Protokoll ({} Zeilen), Anfang:\n{}", log.size(), String.join("\n", log.subList(0, Math.min(14, log.size()))));
				check(log.size() >= 410, "Protokoll zu kurz: " + log.size());
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}

			// Laden wie beim naechsten Beitreten: Chat leeren, gespeicherten Verlauf einsetzen
			context.runOnClient(mc -> {
				ChatState.get().settings().font = FontChoice.MINECRAFT.id;
				ChatState.get().settings().textScale = 100;
				mc.gui.hud.getChat().clearMessages(false);
				mc.gui.hud.getChat().addServerSystemMessage(Component.literal("Neue Sitzung"));
				ChatState.get().insertHistory(ChatState.get().serverKey(), saved);
			});
			context.waitTicks(3);
			int restored = context.computeOnClient(mc -> ((ChatAccess) mc.gui.hud.getChat()).grinderschat$allMessages().size());
			String restoredKinds = context.computeOnClient(ChatPlusClientGameTest::describe);
			check(restored >= saved.size() + 2, "Verlauf nicht geladen: " + restored);
			check(restoredKinds.contains("gespeicherter Verlauf"), "Trennlinie fehlt");
			check(lineOf(restoredKinds, "Geheime Testnachricht").startsWith("PRIVATE"), "Art geht beim Laden verloren");
			context.runOnClient(mc -> mc.gui.hud.getChat().scrollChat(-100000));
			context.setScreen(() -> new ChatScreen("", false));
			context.waitTicks(3);
			context.runOnClient(mc -> mc.gui.hud.getChat().scrollChat(398));
			context.waitTicks(3);
			context.takeScreenshot("09-verlauf-geladen");
			context.setScreen(() -> null);

			// 8) Taste und Befehle
			context.waitTicks(5);
			GrindersChat.LOGGER.info("GAMETEST Fenster vor Tastendruck: {}", context.computeOnClient(ChatPlusClientGameTest::screenName));
			context.runOnClient(mc -> {
				if (mc.gui.screen() != null) {
					mc.gui.setScreen(null);
				}
			});
			context.waitTicks(2);
			context.getInput().pressKey(GrindersChat.menuKey());
			context.waitTicks(5);
			String afterKey = context.computeOnClient(ChatPlusClientGameTest::screenName);
			GrindersChat.LOGGER.info("GAMETEST Fenster nach Taste U: {}", afterKey);
			check(afterKey.equals("SettingsScreen"), "Taste U oeffnet nicht das Menue, sondern: " + afterKey);
			context.takeScreenshot("10-menue-per-taste");
			context.setScreen(() -> null);
			context.waitTicks(2);
			context.getInput().pressKey(GrindersChat.filterKey());
			context.waitTicks(3);
			check(context.computeOnClient(mc -> ChatState.get().settings().onlyPlayers), "Filter-Taste wirkt nicht");
			context.runOnClient(mc -> mc.player.connection.sendCommand("chatplus filter aus"));
			context.waitTicks(2);
			check(!context.computeOnClient(mc -> ChatState.get().settings().onlyPlayers), "/chatplus filter aus wirkt nicht");
			context.runOnClient(mc -> mc.player.connection.sendCommand("chatplus"));
			context.waitTicks(5);
			String afterCmd = context.computeOnClient(ChatPlusClientGameTest::screenName);
			check(afterCmd.equals("SettingsScreen"), "/chatplus oeffnet nicht das Menue, sondern: " + afterCmd);
			context.setScreen(() -> null);

			context.runOnClient(mc -> {
				ChatState.get().settings().debugLog = false;
				ChatState.get().saveSettings();
			});
		}
		GrindersChat.LOGGER.info("GAMETEST fertig");
	}

	/** "ART     | Text" fuer jede Nachricht, aelteste zuerst. */
	private static String describe(Minecraft mc) {
		List<GuiMessage> all = ((ChatAccess) mc.gui.hud.getChat()).grinderschat$allMessages();
		StringBuilder sb = new StringBuilder();
		for (int i = all.size() - 1; i >= 0; i--) {
			GuiMessage m = all.get(i);
			Category c = ChatState.get().metaOf(m).category();
			String name = c.name();
			while (name.length() < 7) {
				name += " ";
			}
			sb.append(name).append(" | ").append(m.content().getString()).append('\n');
		}
		return sb.toString();
	}

	private static String visibleText(Minecraft mc) {
		StringBuilder sb = new StringBuilder();
		for (GuiMessage.Line l : ((ChatAccess) mc.gui.hud.getChat()).grinderschat$lines()) {
			sb.append(l.parent().content().getString()).append('\n');
		}
		return sb.toString();
	}

	private static String screenName(Minecraft mc) {
		return mc.gui.screen() == null ? "kein Fenster" : mc.gui.screen().getClass().getSimpleName();
	}

	private static String lineOf(String described, String needle) {
		for (String l : described.split("\n")) {
			if (l.contains(needle)) {
				return l;
			}
		}
		return "(fehlt) " + needle;
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
