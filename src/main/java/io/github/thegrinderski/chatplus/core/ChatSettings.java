package io.github.thegrinderski.chatplus.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** Alle Einstellungen der Mod, gespeichert als config/grinderschat/einstellungen.json. */
public final class ChatSettings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	// ---------------------------------------------------------------- Aussehen
	/** Hintergrundfarbe als RGB, z. B. 0x000000 */
	public int backgroundColor = 0x000000;
	/** Deckkraft des Hintergrunds in Prozent (0 = durchsichtig) */
	public int backgroundOpacity = 50;
	/** Standard-Schriftfarbe fuer Text ohne eigene Farbe */
	public int textColor = 0xFFFFFF;
	/** Deckkraft der Schrift in Prozent */
	public int textOpacity = 100;
	/** Schriftart, siehe {@link FontChoice} */
	public String font = FontChoice.MINECRAFT.id;
	/** Schatten unter der Schrift */
	public boolean textShadow = true;
	/** Schriftgroesse in Prozent (100 = normal) */
	public int textScale = 100;
	/** zusaetzlicher Zeilenabstand in Prozent einer Zeile (0..100) */
	public int lineSpacing = 0;

	// ------------------------------------------------------- Groesse und Platz
	/** Breite des Chats in Pixeln (bei 100 % Schrift) */
	public int width = 320;
	/** Hoehe, wenn der Chat offen ist (T gedrueckt) */
	public int heightFocused = 180;
	/** Hoehe im Spiel, wenn der Chat zu ist */
	public int heightUnfocused = 90;
	/** Verschiebung nach rechts (Pixel) */
	public int offsetX = 0;
	/** Verschiebung nach oben (Pixel) */
	public int offsetY = 0;

	// ------------------------------------------------------------- Verhalten
	/** Nachrichten im Spiel nach einiger Zeit ausblenden */
	public boolean fadeOut = true;
	/** Sekunden bis zum Ausblenden */
	public int fadeSeconds = 10;
	/** Uhrzeit (Systemzeit beim Eintreffen) vor jeder Nachricht */
	public boolean timestamps = true;
	/** Uhrzeit mit Sekunden */
	public boolean timestampSeconds = true;
	public int timestampColor = 0x9AA0A6;
	/** Verlauf pro Server speichern und beim Beitreten wieder laden */
	public boolean saveHistory = true;
	/** Beim Beitreten so viele gespeicherte Nachrichten laden, 0 = alle */
	public int loadLimit = 0;
	/** jede Nachricht mit Einordnung in eine Protokolldatei schreiben (zum Pruefen des Filters) */
	public boolean debugLog = false;

	// ---------------------------------------------------------------- Filter
	/** Nur Spielerchat und Privatnachrichten zeigen */
	public boolean onlyPlayers = false;
	/** beim Filter auch eigene Nachrichten zeigen */
	public boolean showOwn = true;
	/** Absender muss in der Tabliste stehen (verhindert, dass Serveransagen als Spieler gelten) */
	public boolean requireOnline = true;
	/** Privatnachrichten farbig markieren */
	public boolean highlightPrivate = true;
	public int privateColor = 0xD58CFF;
	/** Knopf "Filter" im offenen Chat anzeigen */
	public boolean filterButton = true;
	/** zusaetzliche Regex-Muster fuer Privatnachrichten */
	public List<String> privatePatterns = new ArrayList<>();
	/** zusaetzliche Regex-Muster fuer Spielerchat, Gruppe 1 oder (?<name>…) = Spielername */
	public List<String> playerPatterns = new ArrayList<>();

	// ---------------------------------------------------------------- Grenzen
	public static final int MIN_WIDTH = 40;
	public static final int MAX_WIDTH = 1200;
	public static final int MIN_HEIGHT = 20;
	public static final int MAX_HEIGHT = 1000;
	public static final int MIN_SCALE = 50;
	public static final int MAX_SCALE = 300;
	public static final int MAX_OFFSET = 2000;

	public static int clamp(int v, int min, int max) {
		return Math.max(min, Math.min(max, v));
	}

	public void sanitize() {
		backgroundColor &= 0xFFFFFF;
		textColor &= 0xFFFFFF;
		timestampColor &= 0xFFFFFF;
		privateColor &= 0xFFFFFF;
		backgroundOpacity = clamp(backgroundOpacity, 0, 100);
		textOpacity = clamp(textOpacity, 10, 100);
		if (FontChoice.byId(font) == null) {
			font = FontChoice.MINECRAFT.id;
		}
		textScale = clamp(textScale, MIN_SCALE, MAX_SCALE);
		lineSpacing = clamp(lineSpacing, 0, 100);
		width = clamp(width, MIN_WIDTH, MAX_WIDTH);
		heightFocused = clamp(heightFocused, MIN_HEIGHT, MAX_HEIGHT);
		heightUnfocused = clamp(heightUnfocused, MIN_HEIGHT, MAX_HEIGHT);
		offsetX = clamp(offsetX, -MAX_OFFSET, MAX_OFFSET);
		offsetY = clamp(offsetY, -MAX_OFFSET, MAX_OFFSET);
		fadeSeconds = clamp(fadeSeconds, 1, 600);
		loadLimit = Math.max(0, loadLimit);
		if (privatePatterns == null) {
			privatePatterns = new ArrayList<>();
		}
		if (playerPatterns == null) {
			playerPatterns = new ArrayList<>();
		}
	}

	public FontChoice fontChoice() {
		FontChoice f = FontChoice.byId(font);
		return f == null ? FontChoice.MINECRAFT : f;
	}

	/** ARGB aus RGB und Deckkraft in Prozent */
	public static int argb(int rgb, int opacityPercent) {
		int a = Math.round(clamp(opacityPercent, 0, 100) * 2.55f);
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	public static String hex(int rgb) {
		return String.format("#%06X", rgb & 0xFFFFFF);
	}

	/** "#ff8800", "ff8800", "#f80" -> RGB, sonst -1 */
	public static int parseHex(String s) {
		if (s == null) {
			return -1;
		}
		String t = s.strip();
		if (t.startsWith("#")) {
			t = t.substring(1);
		}
		if (t.length() == 3) {
			t = "" + t.charAt(0) + t.charAt(0) + t.charAt(1) + t.charAt(1) + t.charAt(2) + t.charAt(2);
		}
		if (t.length() != 6) {
			return -1;
		}
		try {
			return Integer.parseInt(t, 16);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	public ChatSettings copy() {
		ChatSettings c = GSON.fromJson(GSON.toJson(this), ChatSettings.class);
		c.sanitize();
		return c;
	}

	public static ChatSettings load(Path file) throws IOException {
		if (!Files.exists(file)) {
			return new ChatSettings();
		}
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			ChatSettings s = GSON.fromJson(reader, ChatSettings.class);
			if (s == null) {
				s = new ChatSettings();
			}
			s.sanitize();
			return s;
		} catch (JsonParseException e) {
			throw new IOException("Datei ist kein gueltiges JSON: " + file, e);
		}
	}

	public void save(Path file) throws IOException {
		Files.createDirectories(file.getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
			GSON.toJson(this, writer);
		}
		Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
	}
}
