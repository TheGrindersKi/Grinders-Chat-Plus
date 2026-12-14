package io.github.thegrinderski.chatplus.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsAndHistoryTest {
	@TempDir
	Path dir;

	@Test
	void einstellungenSpeichernUndLaden() throws Exception {
		ChatSettings s = new ChatSettings();
		s.backgroundColor = 0x123456;
		s.width = 5000; // wird begrenzt
		s.font = "gibt:esnicht";
		s.sanitize();
		Path f = dir.resolve("e.json");
		s.save(f);
		ChatSettings l = ChatSettings.load(f);
		assertEquals(0x123456, l.backgroundColor);
		assertEquals(ChatSettings.MAX_WIDTH, l.width);
		assertEquals(FontChoice.MINECRAFT, l.fontChoice());
	}

	@Test
	void farben() {
		assertEquals(0xFF8800, ChatSettings.parseHex("#ff8800"));
		assertEquals(0xFF8800, ChatSettings.parseHex("f80"));
		assertEquals(-1, ChatSettings.parseHex("xyz"));
		assertEquals(0x80000000, ChatSettings.argb(0, 50));
		assertEquals("#00FF00", ChatSettings.hex(0x00FF00));
	}

	@Test
	void verlauf() throws Exception {
		Path f = dir.resolve(HistoryFile.fileName("Play.Lumaxia.de:25565"));
		assertEquals("play.lumaxia.de_25565.jsonl", f.getFileName().toString());
		List<HistoryFile.Entry> a = new ArrayList<>();
		for (int i = 0; i < 50; i++) {
			a.add(new HistoryFile.Entry(i, i % 2 == 0 ? Category.PLAYER : Category.SERVER, "{\"text\":\"Nachricht " + i + "\"}"));
		}
		HistoryFile.append(f, a);
		Files.writeString(f, "kaputt\n", java.nio.file.StandardOpenOption.APPEND);
		HistoryFile.append(f, List.of(new HistoryFile.Entry(99, Category.PRIVATE, "\"nur Text\"")));
		List<HistoryFile.Entry> alle = HistoryFile.read(f, 0);
		assertEquals(51, alle.size());
		List<HistoryFile.Entry> letzte = HistoryFile.read(f, 3);
		assertEquals(3, letzte.size());
		assertEquals(Category.PRIVATE, letzte.get(2).category());
		assertEquals("\"nur Text\"", letzte.get(2).componentJson());
		assertNull(HistoryFile.decode("{}"));
	}
}
