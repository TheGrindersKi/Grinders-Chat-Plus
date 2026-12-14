package io.github.thegrinderski.chatplus.ui;

import io.github.thegrinderski.chatplus.ChatState;
import io.github.thegrinderski.chatplus.core.ChatSettings;
import io.github.thegrinderski.chatplus.core.FontChoice;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/**
 * Einstellungsmenue mit vier Reitern. Rechts das Fenster, links laeuft der echte Chat als Vorschau
 * mit, jede Aenderung wirkt sofort.
 */
public class SettingsScreen extends Screen {
	public enum Tab {
		LOOK("grinderschat.tab.look"),
		SIZE("grinderschat.tab.size"),
		HISTORY("grinderschat.tab.history"),
		FILTER("grinderschat.tab.filter");

		final String key;

		Tab(String key) {
			this.key = key;
		}
	}

	private static final int ROW = 22;
	private static final int[] LOAD_LIMITS = {0, 200, 1000, 5000, 20000, 100000};
	private static final int[] PRESETS = {
		0xFFFFFF, 0xD0D0D0, 0x9AA0A6, 0x555555, 0x000000, 0x1B2430, 0x0B3D2E, 0x3B0A45,
		0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5599FF, 0xD58CFF, 0xFF88CC,
	};

	private static Tab lastTab = Tab.LOOK;

	private final Screen parent;
	private Tab tab = lastTab;
	private int px;
	private int py;
	private int pw;
	private int ph;
	private final List<Label> labels = new ArrayList<>();
	private final List<Swatch> swatches = new ArrayList<>();

	private record Label(Component text, int y, Component tooltip) {
	}

	private record Swatch(int x, int y, IntSupplier color) {
	}

	public SettingsScreen(Screen parent) {
		super(Component.translatable("grinderschat.settings.title"));
		this.parent = parent;
	}

	public static void openTab(Tab t) {
		lastTab = t;
	}

	public Tab tab() {
		return tab;
	}

	private static ChatSettings s() {
		return ChatState.get().settings();
	}

	private static void changed() {
		ChatState.get().settingsChanged();
	}

	// ------------------------------------------------------------------ Aufbau

	@Override
	protected void init() {
		labels.clear();
		swatches.clear();
		pw = Math.min(320, width - 16);
		int rows = switch (tab) {
			case LOOK -> 8;
			case SIZE -> 7;
			case HISTORY -> 6;
			case FILTER -> 6;
		};
		ph = 46 + rows * ROW + 6;
		px = width - pw - 8;
		py = Math.max(4, Math.min((height - ph - 28) / 2, height - ph - 30));

		// Reiter
		int tw = (pw - 16) / Tab.values().length;
		int tx = px + 8;
		for (Tab t : Tab.values()) {
			Button b = Button.builder(Component.translatable(t.key), btn -> switchTo(t)).bounds(tx, py + 20, tw - 2, 18).build();
			b.active = t != tab;
			addRenderableWidget(b);
			tx += tw;
		}

		int y = py + 46;
		int cw = controlW();
		int cx = px + pw - 8 - cw;
		switch (tab) {
			case LOOK -> {
				y = color(y, cx, cw, "bg_color", () -> s().backgroundColor, v -> s().backgroundColor = v);
				y = slider(y, cx, cw, "bg_opacity", 0, 100, 5, () -> s().backgroundOpacity, v -> s().backgroundOpacity = v, SettingsScreen::percent);
				y = color(y, cx, cw, "text_color", () -> s().textColor, v -> s().textColor = v);
				y = slider(y, cx, cw, "text_opacity", 10, 100, 5, () -> s().textOpacity, v -> s().textOpacity = v, SettingsScreen::percent);
				y = fontRow(y, cx, cw);
				y = slider(y, cx, cw, "text_scale", ChatSettings.MIN_SCALE, ChatSettings.MAX_SCALE, 5, () -> s().textScale, v -> s().textScale = v, SettingsScreen::percent);
				y = slider(y, cx, cw, "line_spacing", 0, 100, 5, () -> s().lineSpacing, v -> s().lineSpacing = v, SettingsScreen::percent);
				y = toggle(y, cx, cw, "shadow", () -> s().textShadow, v -> s().textShadow = v);
			}
			case SIZE -> {
				int maxW = Math.max(ChatSettings.MIN_WIDTH + 10, Math.min(ChatSettings.MAX_WIDTH, width - 12));
				int maxH = Math.max(ChatSettings.MIN_HEIGHT + 10, Math.min(ChatSettings.MAX_HEIGHT, height - 50));
				y = slider(y, cx, cw, "width", ChatSettings.MIN_WIDTH, maxW, 5, () -> s().width, v -> s().width = v, SettingsScreen::pixels);
				y = slider(y, cx, cw, "height_focused", ChatSettings.MIN_HEIGHT, maxH, 5, () -> s().heightFocused, v -> s().heightFocused = v, SettingsScreen::pixels);
				y = slider(y, cx, cw, "height_unfocused", ChatSettings.MIN_HEIGHT, maxH, 5, () -> s().heightUnfocused, v -> s().heightUnfocused = v, SettingsScreen::pixels);
				y = slider(y, cx, cw, "offset_x", 0, Math.max(10, width - 60), 2, () -> s().offsetX, v -> s().offsetX = v, SettingsScreen::pixels);
				y = slider(y, cx, cw, "offset_y", 0, Math.max(10, height - 60), 2, () -> s().offsetY, v -> s().offsetY = v, SettingsScreen::pixels);
				y = toggle(y, cx, cw, "fade", () -> s().fadeOut, v -> s().fadeOut = v);
				y = slider(y, cx, cw, "fade_seconds", 1, 120, 1, () -> s().fadeSeconds, v -> s().fadeSeconds = v,
						v -> Component.translatable("grinderschat.unit.seconds", v));
			}
			case HISTORY -> {
				y = toggle(y, cx, cw, "timestamps", () -> s().timestamps, v -> s().timestamps = v);
				y = toggle(y, cx, cw, "timestamp_seconds", () -> s().timestampSeconds, v -> s().timestampSeconds = v);
				y = color(y, cx, cw, "timestamp_color", () -> s().timestampColor, v -> s().timestampColor = v);
				y = toggle(y, cx, cw, "save_history", () -> s().saveHistory, v -> s().saveHistory = v);
				y = loadLimitRow(y, cx, cw);
				y = toggle(y, cx, cw, "debug_log", () -> s().debugLog, v -> s().debugLog = v);
			}
			case FILTER -> {
				y = toggle(y, cx, cw, "only_players", () -> s().onlyPlayers, v -> s().onlyPlayers = v);
				y = toggle(y, cx, cw, "show_own", () -> s().showOwn, v -> s().showOwn = v);
				y = toggle(y, cx, cw, "require_online", () -> s().requireOnline, v -> s().requireOnline = v);
				y = toggle(y, cx, cw, "highlight_private", () -> s().highlightPrivate, v -> s().highlightPrivate = v);
				y = color(y, cx, cw, "private_color", () -> s().privateColor, v -> s().privateColor = v);
				y = toggle(y, cx, cw, "filter_button", () -> s().filterButton, v -> s().filterButton = v);
			}
		}

		int by = py + ph + 4;
		addRenderableWidget(Button.builder(Component.translatable("grinderschat.settings.reset"), b -> {
			ChatState.get().resetSettings();
			rebuildWidgets();
		}).bounds(px + 8, by, 100, 20).tooltip(Tooltip.create(Component.translatable("grinderschat.settings.reset.tooltip"))).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(px + pw - 108, by, 100, 20).build());
	}

	private int controlW() {
		return Math.min(150, pw / 2 - 4);
	}

	private void switchTo(Tab t) {
		tab = t;
		lastTab = t;
		rebuildWidgets();
	}

	private void label(String key, int y) {
		String full = "grinderschat.setting." + key;
		labels.add(new Label(Component.translatable(full), y, Component.translatable(full + ".tooltip")));
	}

	// ------------------------------------------------------------------ Bedienelemente

	private int toggle(int y, int cx, int cw, String key, BooleanSupplier get, Consumer<Boolean> set) {
		label(key, y);
		addRenderableWidget(Button.builder(onOff(get.getAsBoolean()), b -> {
			set.accept(!get.getAsBoolean());
			b.setMessage(onOff(get.getAsBoolean()));
			changed();
		}).bounds(cx, y, cw, 20).tooltip(Tooltip.create(Component.translatable("grinderschat.setting." + key + ".tooltip"))).build());
		return y + ROW;
	}

	private int slider(int y, int cx, int cw, String key, int min, int max, int step, IntSupplier get, IntConsumer set, IntFunction<Component> fmt) {
		label(key, y);
		Slider sl = new Slider(cx, y, cw, 20, min, max, step, get.getAsInt(), v -> {
			set.accept(v);
			changed();
		}, fmt);
		sl.setTooltip(Tooltip.create(Component.translatable("grinderschat.setting." + key + ".tooltip")));
		addRenderableWidget(sl);
		return y + ROW;
	}

	private int color(int y, int cx, int cw, String key, IntSupplier get, IntConsumer set) {
		label(key, y);
		EditBox box = new EditBox(font, cx + 24, y + 1, cw - 24, 18, Component.translatable("grinderschat.setting." + key));
		box.setMaxLength(7);
		box.setValue(ChatSettings.hex(get.getAsInt()));
		box.setResponder(text -> {
			int c = ChatSettings.parseHex(text);
			if (c >= 0) {
				set.accept(c);
				changed();
				box.setTextColor(0xFFE0E0E0);
			} else {
				box.setTextColor(0xFFFF6B6B);
			}
		});
		box.setTooltip(Tooltip.create(Component.translatable("grinderschat.color.tooltip")));
		// Farbfeld: Klick wechselt durch Vorlagen (mit Umschalt rueckwaerts)
		Button swatch = Button.builder(Component.empty(), b -> {
			int cur = get.getAsInt();
			int idx = 0;
			for (int i = 0; i < PRESETS.length; i++) {
				if (PRESETS[i] == cur) {
					idx = i;
					break;
				}
			}
			int dir = minecraft.hasShiftDown() ? -1 : 1;
			int next = PRESETS[Math.floorMod(idx + dir, PRESETS.length)];
			box.setValue(ChatSettings.hex(next));
		}).bounds(cx, y, 20, 20).tooltip(Tooltip.create(Component.translatable("grinderschat.color.presets"))).build();
		addRenderableWidget(swatch);
		addRenderableWidget(box);
		swatches.add(new Swatch(cx + 4, y + 4, get));
		return y + ROW;
	}

	private int fontRow(int y, int cx, int cw) {
		label("font", y);
		addRenderableWidget(Button.builder(fontLabel(), b -> {
			FontChoice f = s().fontChoice();
			s().font = (minecraft.hasShiftDown() ? f.previous() : f.next()).id;
			b.setMessage(fontLabel());
			changed();
		}).bounds(cx, y, cw, 20).tooltip(Tooltip.create(Component.translatable("grinderschat.setting.font.tooltip"))).build());
		return y + ROW;
	}

	private static Component fontLabel() {
		FontChoice f = ChatState.get().settings().fontChoice();
		if (f.isDefault()) {
			return Component.literal(f.label);
		}
		// Name in der Schrift selbst zeigen (Runen-Schriften daneben lesbar)
		Component name = Component.literal(f.label).withStyle(st -> st.withFont(new FontDescription.Resource(Identifier.parse(f.id))));
		if (f == FontChoice.GALACTIC || f == FontChoice.ILLAGER) {
			return Component.literal(f.label + " ").append(Component.literal("Aa").withStyle(st -> st.withFont(new FontDescription.Resource(Identifier.parse(f.id)))));
		}
		return name;
	}

	private int loadLimitRow(int y, int cx, int cw) {
		label("load_limit", y);
		addRenderableWidget(Button.builder(loadLabel(), b -> {
			int cur = s().loadLimit;
			int idx = 0;
			for (int i = 0; i < LOAD_LIMITS.length; i++) {
				if (LOAD_LIMITS[i] == cur) {
					idx = i;
				}
			}
			s().loadLimit = LOAD_LIMITS[(idx + 1) % LOAD_LIMITS.length];
			b.setMessage(loadLabel());
			changed();
		}).bounds(cx, y, cw, 20).tooltip(Tooltip.create(Component.translatable("grinderschat.setting.load_limit.tooltip"))).build());
		return y + ROW;
	}

	private static Component loadLabel() {
		int v = ChatState.get().settings().loadLimit;
		return v <= 0 ? Component.translatable("grinderschat.load.all") : Component.translatable("grinderschat.load.last", v);
	}

	private static Component onOff(boolean on) {
		return Component.translatable(on ? "options.on" : "options.off");
	}

	private static Component percent(int v) {
		return Component.literal(v + " %");
	}

	private static Component pixels(int v) {
		return Component.translatable("grinderschat.unit.pixels", v);
	}

	// ------------------------------------------------------------------ Zeichnen

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		// kein Abdunkeln: der Chat links ist die Vorschau
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		// Vorschau: Chat wie geoeffnet, mit allen Einstellungen
		if (minecraft.gui != null && minecraft.gui.hud != null && minecraft.level != null) {
			minecraft.gui.hud.getChat().extractRenderState(g, font, minecraft.gui.hud.getGuiTicks(), mouseX, mouseY,
					ChatComponent.DisplayMode.FOREGROUND, false);
		}

		g.fill(px, py, px + pw, py + ph, 0xEA12161B);
		g.outline(px, py, pw, ph, 0xFF3A4450);
		g.fill(px + 1, py + 1, px + pw - 1, py + 17, 0xFF202830);
		g.centeredText(font, title, px + pw / 2, py + 5, 0xFFEDEFF2);

		int lw = pw - controlW() - 22;
		Label hovered = null;
		for (Label l : labels) {
			String txt = l.text().getString();
			if (font.width(txt) > lw) {
				txt = font.plainSubstrByWidth(txt, lw - font.width("..")) + "..";
			}
			g.text(font, txt, px + 10, l.y() + 6, 0xFFEDEFF2);
			if (mouseX >= px + 6 && mouseX < px + 10 + lw && mouseY >= l.y() && mouseY < l.y() + 20) {
				hovered = l;
			}
		}
		super.extractRenderState(g, mouseX, mouseY, a);
		for (Swatch sw : swatches) {
			g.fill(sw.x() - 1, sw.y() - 1, sw.x() + 13, sw.y() + 13, 0xFF000000);
			g.fill(sw.x(), sw.y(), sw.x() + 12, sw.y() + 12, 0xFF000000 | sw.color().getAsInt());
		}
		if (hovered != null) {
			g.setTooltipForNextFrame(font, font.split(hovered.tooltip(), 220), mouseX, mouseY);
		}
		if (tab == Tab.HISTORY && s().debugLog) {
			g.centeredText(font, Component.translatable("grinderschat.settings.log_hint"), px + pw / 2, py + ph + 28, 0xFFF2C94C);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		ChatState state = ChatState.get();
		state.saveSettings();
		state.rescaleNow();
		minecraft.gui.setScreen(parent);
	}
}
