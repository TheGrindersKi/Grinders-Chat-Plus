package io.github.thegrinderski.chatplus.core;

/**
 * Waehlbare Schriftarten. Die ersten vier bringt Minecraft mit, die anderen liegen in der Mod
 * (freie Lizenzen, siehe assets/grinderschat/font/LIZENZEN.txt).
 */
public enum FontChoice {
	MINECRAFT("minecraft:default", "Minecraft"),
	UNIFORM("minecraft:uniform", "Minecraft (glatt)"),
	FIRA_SANS("grinderschat:fira_sans", "Fira Sans"),
	DEJAVU_SANS("grinderschat:dejavu_sans", "DejaVu Sans"),
	COMIC_RELIEF("grinderschat:comic_relief", "Comic Relief"),
	ANONYMOUS_PRO("grinderschat:anonymous_pro", "Anonymous Pro (Mono)"),
	GALACTIC("minecraft:alt", "Galaktisch"),
	ILLAGER("minecraft:illageralt", "Illager-Runen");

	public final String id;
	public final String label;

	FontChoice(String id, String label) {
		this.id = id;
		this.label = label;
	}

	public boolean isDefault() {
		return this == MINECRAFT;
	}

	public FontChoice next() {
		return values()[(ordinal() + 1) % values().length];
	}

	public FontChoice previous() {
		return values()[(ordinal() + values().length - 1) % values().length];
	}

	public static FontChoice byId(String id) {
		for (FontChoice f : values()) {
			if (f.id.equals(id)) {
				return f;
			}
		}
		return null;
	}
}
