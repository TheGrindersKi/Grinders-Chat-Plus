package io.github.thegrinderski.chatplus;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import io.github.thegrinderski.chatplus.core.Category;
import io.github.thegrinderski.chatplus.core.ChatSettings;
import io.github.thegrinderski.chatplus.core.FontChoice;
import io.github.thegrinderski.chatplus.core.HistoryFile;
import io.github.thegrinderski.chatplus.core.MessageClassifier;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * Laufzeit-Zustand der Mod: Einstellungen, Einordnung jeder Nachricht (Spieler/Privat/Eigene/Server),
 * Darstellung (Uhrzeit, Schrift, Farbe), gespeicherter Verlauf und Protokoll.
 * Alles hier laeuft auf dem Render-Thread von Minecraft; Dateizugriffe gehen in einen eigenen Thread.
 */
public final class ChatState {
	private static final ChatState INSTANCE = new ChatState();
	private static final DateTimeFormatter TIME_S = DateTimeFormatter.ofPattern("HH:mm:ss");
	private static final DateTimeFormatter TIME_M = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
	private static final DateTimeFormatter SEPARATOR_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

	/** Einordnung und Ankunftszeit (Systemzeit) einer Nachricht. */
	public record Meta(Category category, long time, boolean alwaysVisible) {
	}

	public static ChatState get() {
		return INSTANCE;
	}

	private final Path configDir = FabricLoader.getInstance().getConfigDir().resolve("grinderschat");
	private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "GrindersChat-Dateien");
		t.setDaemon(true);
		return t;
	});

	private ChatSettings settings = new ChatSettings();
	private MessageClassifier classifier = new MessageClassifier(List.of(), List.of());
	/** Einordnung je Nachrichtentext (gleiches Objekt wie in GuiMessage.content) */
	private final Map<Component, Meta> meta = Collections.synchronizedMap(new IdentityHashMap<>());

	private final List<HistoryFile.Entry> pendingHistory = new ArrayList<>();
	private final List<String> pendingLog = new ArrayList<>();
	private String serverKey = null;
	private String loadedFor = null;
	private int tickCounter;
	private boolean layoutDirty;
	private long lastRescale;
	private boolean openSettings;
	private Set<String> onlineCache = Set.of();
	private int onlineCacheTick = -1;

	private ChatState() {
	}

	// ------------------------------------------------------------------ Einstellungen

	public ChatSettings settings() {
		return settings;
	}

	public Path configDir() {
		return configDir;
	}

	public Path settingsFile() {
		return configDir.resolve("einstellungen.json");
	}

	public void loadSettings() {
		try {
			settings = ChatSettings.load(settingsFile());
		} catch (IOException e) {
			GrindersChat.LOGGER.warn("Einstellungen konnten nicht gelesen werden, nehme Standard", e);
			settings = new ChatSettings();
		}
		rebuildClassifier();
	}

	public void saveSettings() {
		settings.sanitize();
		try {
			settings.save(settingsFile());
		} catch (IOException e) {
			GrindersChat.LOGGER.warn("Einstellungen konnten nicht gespeichert werden", e);
		}
	}

	public void resetSettings() {
		settings = new ChatSettings();
		rebuildClassifier();
		settingsChanged();
	}

	public void rebuildClassifier() {
		classifier = new MessageClassifier(settings.privatePatterns, settings.playerPatterns);
		for (String err : classifier.patternErrors()) {
			GrindersChat.LOGGER.warn("Ungueltiges Muster in den Einstellungen: {}", err);
		}
	}

	/** Nach jeder Aenderung im Menue: Chat neu umbrechen (gedrosselt, siehe tick). */
	public void settingsChanged() {
		settings.sanitize();
		layoutDirty = true;
	}

	public void rescaleNow() {
		layoutDirty = false;
		lastRescale = System.currentTimeMillis();
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui != null && mc.gui.hud != null) {
			mc.gui.hud.getChat().rescaleChat();
		}
	}

	public void toggleFilter() {
		setFilter(!settings.onlyPlayers);
	}

	public void setFilter(boolean onlyPlayers) {
		settings.onlyPlayers = onlyPlayers;
		saveSettings();
		rescaleNow();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.player.sendOverlayMessage(Component.translatable(onlyPlayers ? "grinderschat.msg.filter_on" : "grinderschat.msg.filter_off"));
		}
	}

	public void requestOpenSettings() {
		openSettings = true;
	}

	public boolean consumeOpenSettings() {
		boolean b = openSettings;
		openSettings = false;
		return b;
	}

	// ------------------------------------------------------------------ Groessen fuer den Chat

	public int chatWidth(int guiWidth) {
		int max = Math.max(ChatSettings.MIN_WIDTH, guiWidth - 12 - Math.max(0, settings.offsetX));
		return Math.min(settings.width, max);
	}

	public int chatHeight(boolean focused) {
		return focused ? settings.heightFocused : settings.heightUnfocused;
	}

	public double chatScale() {
		return settings.textScale / 100.0;
	}

	public double lineSpacing() {
		return settings.lineSpacing / 100.0;
	}

	public int lineHeight() {
		return (int) (9.0 * (lineSpacing() + 1.0));
	}

	/** Wert fuer die Minecraft-Option "Chat-Deckkraft", aus der Schrift-Deckkraft in Prozent. */
	public double vanillaTextOpacity() {
		return Math.max(0.0, (settings.textOpacity / 100.0 - 0.1) / 0.9);
	}

	public double backgroundOpacity() {
		return settings.backgroundOpacity / 100.0;
	}

	/** Deckkraft einer Zeile im geschlossenen Chat (Ausblenden nach der eingestellten Zeit). */
	public float alpha(int nowTicks, int addedTicks) {
		if (!settings.fadeOut) {
			return 1.0F;
		}
		double fadeTicks = settings.fadeSeconds * 20.0;
		double t = 1.0 - (nowTicks - addedTicks) / fadeTicks;
		t *= 10.0;
		t = Math.max(0.0, Math.min(1.0, t));
		return (float) (t * t);
	}

	// ------------------------------------------------------------------ Einordnen und Darstellen

	public Meta metaOf(GuiMessage m) {
		Meta x = meta.get(m.content());
		if (x != null) {
			return x;
		}
		return new Meta(m.source() == GuiMessageSource.PLAYER ? Category.PLAYER : Category.SERVER, 0L, false);
	}

	public boolean isVisible(GuiMessage m) {
		Meta x = metaOf(m);
		return x.alwaysVisible() || MessageClassifier.visible(x.category(), settings.onlyPlayers, settings.showOwn);
	}

	/** Neue Nachricht, bevor sie in den Chat kommt. */
	public void onIncoming(Component contents, GuiMessageSource source, GuiMessageTag tag) {
		long now = System.currentTimeMillis();
		String text = contents.getString();
		Category cat;
		if (source == GuiMessageSource.SYSTEM_CLIENT) {
			// Meldungen vom eigenen Spiel (Befehlsausgaben, Mods) gehoeren nicht zum Spielerchat
			cat = Category.SERVER;
		} else {
			cat = classifier.classify(new MessageClassifier.Input(text, source == GuiMessageSource.PLAYER, ownName(), onlineNames(), settings.requireOnline));
		}
		meta.put(contents, new Meta(cat, now, false));

		if (settings.debugLog) {
			boolean visible = MessageClassifier.visible(cat, true, settings.showOwn);
			String line = LOG_TIME.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault()))
					+ " | " + pad(cat.name(), 7)
					+ " | quelle=" + pad(source.name(), 13)
					+ " | tag=" + pad(tagName(tag), 12)
					+ " | im Filter " + (visible ? "SICHTBAR " : "versteckt")
					+ " | " + text.replace("\n", "\\n")
					+ " | " + encode(contents);
			synchronized (pendingLog) {
				pendingLog.add(line);
			}
		}
		if (settings.saveHistory && serverKey != null) {
			synchronized (pendingHistory) {
				pendingHistory.add(new HistoryFile.Entry(now, cat, encode(contents)));
			}
		}
	}

	private static String tagName(GuiMessageTag tag) {
		if (tag == null) {
			return "keiner";
		}
		if (tag.logTag() != null) {
			return tag.logTag();
		}
		return tag.icon() != null ? tag.icon().name().toLowerCase(Locale.ROOT) : "ohne-name";
	}

	private static String pad(String s, int n) {
		StringBuilder b = new StringBuilder(s);
		while (b.length() < n) {
			b.append(' ');
		}
		return b.toString();
	}

	private static String ownName() {
		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener c = mc.getConnection();
		if (c != null) {
			return c.getLocalGameProfile().name();
		}
		return mc.getUser() != null ? mc.getUser().getName() : "";
	}

	/** Namen aus der Tabliste (klein), auch Spitznamen aus der Anzeige. Einmal pro Tick neu. */
	private Set<String> onlineNames() {
		if (onlineCacheTick == tickCounter) {
			return onlineCache;
		}
		Set<String> out = new HashSet<>();
		ClientPacketListener c = Minecraft.getInstance().getConnection();
		if (c != null) {
			for (PlayerInfo p : c.getOnlinePlayers()) {
				out.add(p.getProfile().name().toLowerCase(Locale.ROOT));
				Component display = p.getTabListDisplayName();
				if (display != null) {
					for (String token : MessageClassifier.clean(display.getString()).split("[^A-Za-z0-9_]+")) {
						if (token.length() >= 3 && token.length() <= 16) {
							out.add(token.toLowerCase(Locale.ROOT));
						}
					}
				}
			}
		}
		onlineCache = out;
		onlineCacheTick = tickCounter;
		return out;
	}

	/** Zeilen einer Nachricht so, wie sie im Chat stehen: Uhrzeit, Markierung, Schrift, Farbe. */
	public List<FormattedCharSequence> splitLines(GuiMessage m, Font font, int maxWidth) {
		GuiMessageTag tag = m.tag();
		if (tag != null && tag.icon() != null) {
			maxWidth -= tag.icon().width + 4 + 2;
		}
		return ComponentRenderUtils.wrapComponents(decorate(m), Math.max(10, maxWidth), font);
	}

	public Component decorate(GuiMessage m) {
		Meta x = meta.get(m.content());
		Style base = Style.EMPTY.withColor(settings.textColor);
		FontChoice fc = settings.fontChoice();
		if (!fc.isDefault()) {
			base = base.withFont(new FontDescription.Resource(Identifier.parse(fc.id)));
		}
		if (!settings.textShadow) {
			base = base.withoutShadow();
		}
		MutableComponent root = Component.empty().withStyle(base);
		if (settings.timestamps && x != null && x.time() > 0) {
			LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(x.time()), ZoneId.systemDefault());
			String clock = (settings.timestampSeconds ? TIME_S : TIME_M).format(t);
			root.append(Component.literal("[" + clock + "] ").withColor(settings.timestampColor));
		}
		if (settings.highlightPrivate && x != null && x.category() == Category.PRIVATE) {
			root.append(Component.literal("✉ ").withColor(settings.privateColor));
		}
		root.append(m.content());
		return root;
	}

	// ------------------------------------------------------------------ Verbindung, Verlauf, Dateien

	public static String serverKeyOf(ClientPacketListener handler) {
		if (handler.getServerData() != null) {
			return handler.getServerData().ip;
		}
		return "einzelspieler";
	}

	public String serverKey() {
		return serverKey;
	}

	public Path historyFile() {
		return configDir.resolve("verlauf").resolve(HistoryFile.fileName(serverKey));
	}

	public Path logFile() {
		String name = HistoryFile.fileName(serverKey).replace(".jsonl", "");
		return configDir.resolve("protokoll").resolve(name + "_" + DAY.format(LocalDate.now()) + ".log");
	}

	public void onJoin(ClientPacketListener handler, Minecraft mc) {
		serverKey = serverKeyOf(handler);
		if (settings.debugLog) {
			synchronized (pendingLog) {
				pendingLog.add("========== Verbunden mit " + serverKey + " um " + LOG_TIME.format(LocalDateTime.now())
						+ " als " + handler.getLocalGameProfile().name() + " ==========");
			}
		}
		if (!settings.saveHistory || serverKey.equals(loadedFor)) {
			return;
		}
		String key = serverKey;
		Path file = historyFile();
		int limit = settings.loadLimit;
		CompletableFuture.supplyAsync(() -> {
			try {
				return HistoryFile.read(file, limit);
			} catch (IOException e) {
				GrindersChat.LOGGER.warn("Verlauf konnte nicht gelesen werden: {}", file, e);
				return List.<HistoryFile.Entry>of();
			}
		}, io).thenAcceptAsync(entries -> insertHistory(key, entries), mc);
	}

	/** Gespeicherte Nachrichten unter die aktuellen haengen, mit Trennlinie dazwischen. */
	public void insertHistory(String key, List<HistoryFile.Entry> entries) {
		if (!key.equals(serverKey) || entries.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		ChatComponent chat = mc.gui.hud.getChat();
		List<GuiMessage> all = ((ChatAccess) chat).grinderschat$allMessages();
		int added = mc.gui.hud.getGuiTicks() - 1_000_000;
		RegistryAccess reg = mc.getConnection() != null ? mc.getConnection().registryAccess() : null;

		long last = entries.get(entries.size() - 1).time();
		String when = last > 0 ? SEPARATOR_TIME.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(last), ZoneId.systemDefault())) : "?";
		Component sep = Component.translatable("grinderschat.history.separator", entries.size(), when)
				.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC);
		meta.put(sep, new Meta(Category.SERVER, 0L, true));
		all.add(new GuiMessage(added, sep, null, GuiMessageSource.SYSTEM_CLIENT, null));
		for (int i = entries.size() - 1; i >= 0; i--) {
			HistoryFile.Entry e = entries.get(i);
			Component c = decode(e.componentJson(), reg);
			meta.put(c, new Meta(e.category(), e.time(), false));
			GuiMessageSource src = e.category() == Category.SERVER ? GuiMessageSource.SYSTEM_SERVER : GuiMessageSource.PLAYER;
			all.add(new GuiMessage(added, c, null, src, null));
		}
		loadedFor = key;
		chat.rescaleChat();
		GrindersChat.LOGGER.info("Verlauf geladen: {} Nachrichten fuer {}", entries.size(), key);
	}

	public void onDisconnect() {
		flush();
		serverKey = null;
		loadedFor = null;
	}

	public void onCleared() {
		meta.clear();
		loadedFor = null;
	}

	/** Gespeicherten Verlauf des aktuellen Servers loeschen. */
	public void deleteHistory() {
		if (serverKey == null) {
			return;
		}
		Path f = historyFile();
		synchronized (pendingHistory) {
			pendingHistory.clear();
		}
		io.submit(() -> {
			try {
				Files.deleteIfExists(f);
			} catch (IOException e) {
				GrindersChat.LOGGER.warn("Verlauf konnte nicht geloescht werden", e);
			}
		});
	}

	public void tick(Minecraft mc) {
		tickCounter++;
		if (layoutDirty && System.currentTimeMillis() - lastRescale > 150) {
			rescaleNow();
		}
		if (tickCounter % 40 == 0) {
			flush();
		}
	}

	/** Gesammelte Zeilen in die Dateien schreiben (im Hintergrund). */
	public void flush() {
		List<HistoryFile.Entry> h;
		synchronized (pendingHistory) {
			h = new ArrayList<>(pendingHistory);
			pendingHistory.clear();
		}
		List<String> l;
		synchronized (pendingLog) {
			l = new ArrayList<>(pendingLog);
			pendingLog.clear();
		}
		if (h.isEmpty() && l.isEmpty()) {
			return;
		}
		Path hf = serverKey != null ? historyFile() : null;
		Path lf = logFile();
		io.submit(() -> {
			try {
				if (hf != null && !h.isEmpty()) {
					HistoryFile.append(hf, h);
				}
				if (!l.isEmpty()) {
					Files.createDirectories(lf.getParent());
					try (BufferedWriter w = Files.newBufferedWriter(lf, StandardCharsets.UTF_8,
							StandardOpenOption.CREATE, StandardOpenOption.APPEND, StandardOpenOption.WRITE)) {
						for (String s : l) {
							w.write(s);
							w.newLine();
						}
					}
				}
			} catch (IOException e) {
				GrindersChat.LOGGER.warn("Chat-Dateien konnten nicht geschrieben werden", e);
			}
		});
	}

	/** Wartet, bis alle Dateien geschrieben sind (beim Beenden und im Test). */
	public void flushAndWait() {
		flush();
		try {
			io.submit(() -> { }).get();
		} catch (Exception e) {
			GrindersChat.LOGGER.warn("Warten auf Dateien abgebrochen", e);
		}
	}

	// ------------------------------------------------------------------ Text <-> JSON

	private static String encode(Component c) {
		try {
			Minecraft mc = Minecraft.getInstance();
			RegistryAccess reg = mc.getConnection() != null ? mc.getConnection().registryAccess() : null;
			JsonElement json = reg != null
					? ComponentSerialization.CODEC.encodeStart(reg.createSerializationContext(JsonOps.INSTANCE), c).getOrThrow()
					: ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, c).getOrThrow();
			return json.toString();
		} catch (RuntimeException e) {
			return new JsonPrimitive(c.getString()).toString();
		}
	}

	private static Component decode(String json, RegistryAccess reg) {
		try {
			JsonElement el = JsonParser.parseString(json);
			return reg != null
					? ComponentSerialization.CODEC.parse(reg.createSerializationContext(JsonOps.INSTANCE), el).getOrThrow()
					: ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, el).getOrThrow();
		} catch (RuntimeException e) {
			return Component.literal(json);
		}
	}
}
