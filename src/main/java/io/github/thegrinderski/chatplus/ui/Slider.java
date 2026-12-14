package io.github.thegrinderski.chatplus.ui;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/** Schieberegler fuer ganze Zahlen von min bis max in Schritten von step. */
public class Slider extends AbstractSliderButton {
	private final int min;
	private final int max;
	private final int step;
	private final IntConsumer setter;
	private final IntFunction<Component> label;

	public Slider(int x, int y, int w, int h, int min, int max, int step, int current, IntConsumer setter, IntFunction<Component> label) {
		super(x, y, w, h, Component.empty(), toValue(current, min, max));
		this.min = min;
		this.max = max;
		this.step = Math.max(1, step);
		this.setter = setter;
		this.label = label;
		updateMessage();
	}

	private static double toValue(int v, int min, int max) {
		if (max <= min) {
			return 0;
		}
		return Math.max(0, Math.min(1, (v - min) / (double) (max - min)));
	}

	public int current() {
		double v = min + value * (max - min);
		int r = (int) Math.round(v / step) * step;
		return Math.max(min, Math.min(max, r));
	}

	@Override
	protected void updateMessage() {
		if (label != null) {
			setMessage(label.apply(current()));
		}
	}

	@Override
	protected void applyValue() {
		if (setter != null) {
			setter.accept(current());
		}
	}
}
