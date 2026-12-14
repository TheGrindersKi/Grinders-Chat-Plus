package io.github.thegrinderski.chatplus.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Entscheidet anhand des reinen Texts (ohne Farben), ob eine Chatzeile von einem Spieler stammt,
 * eine Privatnachricht ist oder vom Server kommt. Reines Java, damit es ohne Minecraft testbar ist.
 *
 * <p>Viele Server (auch Lumaxia) schicken Spielerchat als Systemnachricht mit eigenem Format,
 * z. B. "[Rang] Name » Text". Erkannt wird deshalb ein Absender vor einem Trennzeichen; mit
 * "Nur echte Spieler" muss dieser Name in der Tabliste stehen, damit Serveransagen wie
 * "Lumaxia » Willkommen" nicht als Spielerchat durchrutschen.
 */
public final class MessageClassifier {
	private static final String NAME = "[A-Za-z0-9_]{2,16}";
	private static final Pattern FORMAT_CODES = Pattern.compile("§[0-9a-fk-orA-FK-OR#x]");
	private static final Pattern LEADING_TIME = Pattern.compile("^\\s*\\[?\\d{1,2}:\\d{2}(?::\\d{2})?\\]?\\s+");

	/** eingebaute Muster fuer Privatnachrichten (gross/klein egal) */
	private static final List<Pattern> BUILTIN_PRIVATE = List.of(
			// [Name -> mir] Text, [Ich -> Name] Text, [Name ➜ Du] …
			Pattern.compile("^\\[\\s*[^\\]]{1,48}?\\s*(?:->|→|➜|➡|=>|»|>>)\\s*[^\\]]{1,48}?\\]"),
			// Name -> mir: Text, Ich -> Name: Text (ohne Klammern nur mit Pronomen)
			Pattern.compile("^(?:\\S+\\s+){0,2}" + NAME + "\\s*(?:->|→|➜|➡|=>)\\s*(?:mir|mich|me|dir|dich|du|you|ich)\\b", Pattern.CASE_INSENSITIVE),
			Pattern.compile("^(?:ich|du|me|you)\\s*(?:->|→|➜|➡|=>)\\s*" + NAME, Pattern.CASE_INSENSITIVE),
			// Vanilla und viele Plugins
			Pattern.compile("\\b(?:whispers to you|flüstert dir zu|flüstert dir)\\b", Pattern.CASE_INSENSITIVE),
			Pattern.compile("^(?:you whisper to|you whispered to|du flüsterst)\\b", Pattern.CASE_INSENSITIVE),
			Pattern.compile("^\\[(?:msg|pm|dm|privat|private|whisper|flüstern|tell)\\]", Pattern.CASE_INSENSITIVE),
			Pattern.compile("^(?:msg|pm|dm|privat|private|whisper|flüstern|tell)\\s*(?:»|>>|:|\\|)", Pattern.CASE_INSENSITIVE),
			Pattern.compile("^(?:von|an|from|to)\\s+" + NAME + "\\s*(?::|»|>>|>)", Pattern.CASE_INSENSITIVE));

	/** Vanilla-Format: "<Name> Text" (der Name kann Rang-Text enthalten) */
	private static final Pattern ANGLE = Pattern.compile("^<([^>]{1,48})>\\s");
	/** Trennzeichen nach dem Absender: "[Rang] Name » Text", "Name: Text", "Rang | Name > Text" … */
	private static final Pattern SEPARATOR = Pattern.compile("\\s*(?:»|>>|›|➜|➤|→|:|\\||>)\\s");
	private static final Pattern SERVER_SPEAKER = Pattern.compile("^[\\[<](?:Server|Konsole|Console|Rcon)[\\]>]", Pattern.CASE_INSENSITIVE);
	private static final Pattern LOWER_WORD = Pattern.compile("(?:^|\\s)\\p{Ll}\\p{L}+\\s");
	private static final Pattern NAME_TOKEN = Pattern.compile(NAME);

	private final List<Pattern> privatePatterns = new ArrayList<>();
	private final List<Pattern> playerPatterns = new ArrayList<>();
	private final List<String> patternErrors = new ArrayList<>();

	public MessageClassifier(List<String> extraPrivate, List<String> extraPlayer) {
		compile(extraPrivate, privatePatterns);
		compile(extraPlayer, playerPatterns);
	}

	private void compile(List<String> src, List<Pattern> out) {
		if (src == null) {
			return;
		}
		for (String s : src) {
			if (s == null || s.isBlank()) {
				continue;
			}
			try {
				out.add(Pattern.compile(s, Pattern.CASE_INSENSITIVE));
			} catch (PatternSyntaxException e) {
				patternErrors.add(s + " (" + e.getDescription() + ")");
			}
		}
	}

	public List<String> patternErrors() {
		return patternErrors;
	}

	/** Eingaben fuer eine Einordnung. */
	public record Input(String text, boolean signedPlayerChat, String ownName, Set<String> onlineNamesLower, boolean requireOnline) {
	}

	public Category classify(Input in) {
		String text = clean(in.text());
		if (text.isEmpty()) {
			return Category.SERVER;
		}
		if (isPrivate(text)) {
			return Category.PRIVATE;
		}
		if (SERVER_SPEAKER.matcher(text).find()) {
			// /say und Ansagen der Konsole kommen technisch als Chat, sind aber vom Server
			return Category.SERVER;
		}
		String own = in.ownName() == null ? "" : in.ownName().toLowerCase(Locale.ROOT);
		List<String> candidates = senderCandidates(text);
		if (in.signedPlayerChat()) {
			// vom Spiel als Spielerchat geliefert: Absender nur noch fuer "eigene" pruefen
			for (String c : candidates) {
				if (c.equalsIgnoreCase(own)) {
					return Category.OWN;
				}
			}
			return Category.PLAYER;
		}
		for (String c : candidates) {
			String lower = c.toLowerCase(Locale.ROOT);
			if (!own.isEmpty() && lower.equals(own)) {
				return Category.OWN;
			}
			if (in.onlineNamesLower() != null && in.onlineNamesLower().contains(lower)) {
				return Category.PLAYER;
			}
		}
		if (!in.requireOnline() && !candidates.isEmpty()) {
			return Category.PLAYER;
		}
		return Category.SERVER;
	}

	public boolean isPrivate(String cleanText) {
		for (Pattern p : privatePatterns) {
			if (p.matcher(cleanText).find()) {
				return true;
			}
		}
		for (Pattern p : BUILTIN_PRIVATE) {
			if (p.matcher(cleanText).find()) {
				return true;
			}
		}
		return false;
	}

	/** Absendername am Zeilenanfang oder null (erster Kandidat). */
	public String senderOf(String cleanText) {
		List<String> c = senderCandidates(cleanText);
		return c.isEmpty() ? null : c.get(0);
	}

	/**
	 * Moegliche Absendernamen am Zeilenanfang, der wahrscheinlichste zuerst. Bei "Rang | Name > Text"
	 * gibt es mehrere Trennzeichen; jeder Teil davor kann den Namen enthalten.
	 */
	public List<String> senderCandidates(String cleanText) {
		List<String> out = new ArrayList<>();
		for (Pattern p : playerPatterns) {
			Matcher m = p.matcher(cleanText);
			if (m.find()) {
				String g = group(m);
				if (g != null) {
					out.add(g);
				}
			}
		}
		Matcher m = ANGLE.matcher(cleanText);
		if (m.find()) {
			String n = lastName(m.group(1));
			if (n != null) {
				out.add(n);
			}
			return out;
		}
		if (startsWithArrow(cleanText)) {
			return out;
		}
		String head = cleanText.length() > 64 ? cleanText.substring(0, 64) : cleanText;
		Matcher sep = SEPARATOR.matcher(head);
		while (sep.find()) {
			String prefix = head.substring(0, sep.start()).strip();
			if (prefix.isEmpty()) {
				continue;
			}
			// hoechstens Rang + Name (+ Clan): mehr Woerter sind eher ein Satz vom Server
			if (prefix.split("\\s+").length > 5) {
				break;
			}
			// kleingeschriebene Woerter vor dem Namen ("Kopfgeld auf Steve: 500") = Satz, kein Rang
			if (LOWER_WORD.matcher(prefix).find()) {
				continue;
			}
			String n = lastName(prefix);
			if (n != null && !out.contains(n)) {
				out.add(n);
			}
		}
		return out;
	}

	private static boolean startsWithArrow(String s) {
		return s.startsWith("→") || s.startsWith("->") || s.startsWith("»") || s.startsWith(">") || s.startsWith("➜");
	}

	private static String group(Matcher m) {
		try {
			String n = m.group("name");
			if (n != null) {
				return n;
			}
		} catch (IllegalArgumentException ignored) {
			// keine Gruppe "name"
		}
		return m.groupCount() >= 1 ? m.group(1) : null;
	}

	/** letzter Name-artiger Teil, z. B. "[VIP] Steve" -> "Steve" */
	static String lastName(String prefix) {
		Matcher t = NAME_TOKEN.matcher(prefix);
		String last = null;
		while (t.find()) {
			last = t.group();
		}
		if (last == null || last.length() < 3) {
			return null;
		}
		return last;
	}

	public static String clean(String text) {
		if (text == null) {
			return "";
		}
		String s = FORMAT_CODES.matcher(text).replaceAll("");
		s = LEADING_TIME.matcher(s).replaceFirst("");
		return s.strip();
	}

	/** Filter "Nur Spieler": welche Arten bleiben sichtbar. */
	public static boolean visible(Category c, boolean onlyPlayers, boolean showOwn) {
		if (!onlyPlayers) {
			return true;
		}
		return switch (c) {
			case PLAYER, PRIVATE -> true;
			case OWN -> showOwn;
			case SERVER -> false;
		};
	}
}
