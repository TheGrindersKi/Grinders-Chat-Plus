package io.github.thegrinderski.chatplus.core;

/** Art einer Chatzeile, entscheidet ueber den Filter "Nur Spieler". */
public enum Category {
	/** normaler Chat eines anderen Spielers */
	PLAYER,
	/** Privatnachricht (/msg), empfangen oder gesendet */
	PRIVATE,
	/** eigene Chatnachricht */
	OWN,
	/** alles andere: Server, Plugins, Befehlsausgaben, Mods */
	SERVER;

	public static Category parse(String s) {
		if (s != null) {
			for (Category c : values()) {
				if (c.name().equalsIgnoreCase(s)) {
					return c;
				}
			}
		}
		return SERVER;
	}
}
