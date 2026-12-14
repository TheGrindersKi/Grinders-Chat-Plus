package io.github.thegrinderski.chatplus.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MessageClassifierTest {
	private final MessageClassifier c = new MessageClassifier(List.of(), List.of());
	private static final Set<String> ONLINE = Set.of("steve", "alex", "thegrinder", "notch_99");

	private Category sys(String text) {
		return c.classify(new MessageClassifier.Input(text, false, "TheGrinder", ONLINE, true));
	}

	@Test
	void spielerchatMitVerschiedenenFormaten() {
		assertEquals(Category.PLAYER, sys("<Steve> hallo"));
		assertEquals(Category.PLAYER, sys("[VIP] Steve » hallo zusammen"));
		assertEquals(Category.PLAYER, sys("Alex: na?"));
		assertEquals(Category.PLAYER, sys("Spieler | Notch_99 > hi"));
		assertEquals(Category.PLAYER, sys("§7[§aVIP§7] §fSteve §8» §7test"));
		assertEquals(Category.PLAYER, sys("[12:30] Steve » mit Zeitstempel"));
	}

	@Test
	void eigeneNachricht() {
		assertEquals(Category.OWN, sys("<TheGrinder> ich"));
		assertEquals(Category.OWN, sys("[Admin] TheGrinder » ich auch"));
		assertEquals(Category.OWN, c.classify(new MessageClassifier.Input("<TheGrinder> signiert", true, "TheGrinder", ONLINE, true)));
	}

	@Test
	void privatnachrichten() {
		assertEquals(Category.PRIVATE, sys("[Steve -> mir] geheim"));
		assertEquals(Category.PRIVATE, sys("[Ich -> Alex] auch geheim"));
		assertEquals(Category.PRIVATE, sys("Steve → Dir: hallo"));
		assertEquals(Category.PRIVATE, sys("Steve whispers to you: hi"));
		assertEquals(Category.PRIVATE, sys("You whisper to Alex: hi"));
		assertEquals(Category.PRIVATE, sys("Steve flüstert dir zu: hi"));
		assertEquals(Category.PRIVATE, sys("[MSG] Steve » hi"));
		assertEquals(Category.PRIVATE, sys("Von Steve: hi"));
	}

	@Test
	void serverNachrichten() {
		assertEquals(Category.SERVER, sys("Lumaxia » Willkommen auf dem Server!"));
		assertEquals(Category.SERVER, sys("Steve hat den Server betreten"));
		assertEquals(Category.SERVER, sys("→ Schreibe als Erster: Diamantschwert"));
		assertEquals(Category.SERVER, sys("Entziffere · 60 Sekunden · 1–5 Kristalle"));
		assertEquals(Category.SERVER, sys("Tipp: Nutze /hilfe für alle Befehle"));
		assertEquals(Category.SERVER, sys("Du hast 5 Kristalle erhalten: danke für deine Treue"));
		assertEquals(Category.SERVER, sys(""));
		assertEquals(Category.SERVER, sys("Kopfgeld auf Steve: 500"));
		assertEquals(Category.SERVER, c.classify(new MessageClassifier.Input("[Server] Neustart in 5 Minuten", true, "TheGrinder", ONLINE, true)));
	}

	@Test
	void ohneTablistenPruefung() {
		Category k = c.classify(new MessageClassifier.Input("Unbekannt » hi", false, "TheGrinder", ONLINE, false));
		assertEquals(Category.PLAYER, k);
	}

	@Test
	void eigeneMuster() {
		MessageClassifier x = new MessageClassifier(List.of("^\\(Flüster\\)"), List.of("^#(?<name>\\w+)~"));
		assertEquals(Category.PRIVATE, x.classify(new MessageClassifier.Input("(Flüster) Steve: hi", false, "Me", ONLINE, true)));
		assertEquals(Category.PLAYER, x.classify(new MessageClassifier.Input("#Alex~ hi", false, "Me", ONLINE, true)));
		MessageClassifier kaputt = new MessageClassifier(List.of("(("), List.of());
		assertEquals(1, kaputt.patternErrors().size());
	}

	@Test
	void filter() {
		assertTrue(MessageClassifier.visible(Category.SERVER, false, false));
		assertEquals(false, MessageClassifier.visible(Category.SERVER, true, true));
		assertEquals(true, MessageClassifier.visible(Category.PRIVATE, true, false));
		assertEquals(false, MessageClassifier.visible(Category.OWN, true, false));
		assertEquals(true, MessageClassifier.visible(Category.OWN, true, true));
	}
}
