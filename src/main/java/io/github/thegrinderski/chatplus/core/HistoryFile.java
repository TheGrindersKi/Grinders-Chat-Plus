package io.github.thegrinderski.chatplus.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Gespeicherter Verlauf eines Servers: eine JSON-Zeile pro Nachricht
 * {"t": Zeit in ms, "k": Art, "c": Text als Minecraft-JSON}. Neue Nachrichten werden nur angehaengt,
 * so bleibt auch ein sehr langer Verlauf schnell.
 */
public final class HistoryFile {
	public record Entry(long time, Category category, String componentJson) {
	}

	private HistoryFile() {
	}

	/** Dateiname aus der Serveradresse, z. B. "play.lumaxia.de:25565" -> "play.lumaxia.de_25565.jsonl" */
	public static String fileName(String server) {
		String s = server == null || server.isBlank() ? "einzelspieler" : server.toLowerCase(Locale.ROOT);
		s = s.replaceAll("[^a-z0-9._-]", "_");
		if (s.length() > 80) {
			s = s.substring(0, 80);
		}
		return s + ".jsonl";
	}

	public static String encode(Entry e) {
		JsonObject o = new JsonObject();
		o.addProperty("t", e.time());
		o.addProperty("k", e.category().name());
		o.add("c", JsonParser.parseString(e.componentJson()));
		return o.toString();
	}

	public static Entry decode(String line) {
		if (line == null || line.isBlank()) {
			return null;
		}
		try {
			JsonObject o = JsonParser.parseString(line).getAsJsonObject();
			long t = o.has("t") ? o.get("t").getAsLong() : 0L;
			Category k = Category.parse(o.has("k") ? o.get("k").getAsString() : null);
			if (!o.has("c")) {
				return null;
			}
			return new Entry(t, k, o.get("c").toString());
		} catch (JsonParseException | IllegalStateException | UnsupportedOperationException e) {
			return null;
		}
	}

	public static void append(Path file, List<Entry> entries) throws IOException {
		if (entries.isEmpty()) {
			return;
		}
		Files.createDirectories(file.getParent());
		try (BufferedWriter w = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
				StandardOpenOption.CREATE, StandardOpenOption.APPEND, StandardOpenOption.WRITE)) {
			for (Entry e : entries) {
				w.write(encode(e));
				w.newLine();
			}
		}
	}

	/** Liest die Datei; limit > 0 = nur die letzten limit Eintraege. Kaputte Zeilen werden uebersprungen. */
	public static List<Entry> read(Path file, int limit) throws IOException {
		if (!Files.exists(file)) {
			return List.of();
		}
		Deque<Entry> out = new ArrayDeque<>();
		try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
			lines.forEach(l -> {
				Entry e = decode(l);
				if (e != null) {
					out.addLast(e);
					if (limit > 0 && out.size() > limit) {
						out.removeFirst();
					}
				}
			});
		}
		return new ArrayList<>(out);
	}
}
