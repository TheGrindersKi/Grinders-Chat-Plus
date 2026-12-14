package io.github.thegrinderski.chatplus;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;

/**
 * Huelle um das Zeichnen des Chats: faerbt den (sonst schwarzen) Hintergrund ein und verschiebt den
 * ganzen Chat. Gilt auch fuer das Erkennen von Klicks, damit Links an der verschobenen Stelle gehen.
 */
public final class StyledChatGraphics implements ChatComponent.ChatGraphicsAccess {
	private final ChatComponent.ChatGraphicsAccess delegate;
	private final int backgroundRgb;
	private final float dx;
	private final float dy;

	public StyledChatGraphics(ChatComponent.ChatGraphicsAccess delegate, int backgroundRgb, int offsetX, int offsetY) {
		this.delegate = delegate;
		this.backgroundRgb = backgroundRgb & 0xFFFFFF;
		this.dx = offsetX;
		this.dy = -offsetY;
	}

	@Override
	public void updatePose(Consumer<Matrix3x2f> updater) {
		delegate.updatePose(pose -> {
			pose.translate(dx, dy);
			updater.accept(pose);
		});
	}

	@Override
	public void fill(int x0, int y0, int x1, int y1, int color) {
		if ((color & 0xFFFFFF) == 0) {
			color = (color & 0xFF000000) | backgroundRgb;
		}
		delegate.fill(x0, y0, x1, y1, color);
	}

	@Override
	public boolean handleMessage(int textTop, float opacity, FormattedCharSequence message) {
		return delegate.handleMessage(textTop, opacity, message);
	}

	@Override
	public void handleTag(int x0, int y0, int x1, int y1, float opacity, GuiMessageTag tag) {
		delegate.handleTag(x0, y0, x1, y1, opacity, tag);
	}

	@Override
	public void handleTagIcon(int left, int bottom, boolean forceVisible, GuiMessageTag tag, GuiMessageTag.Icon icon) {
		delegate.handleTagIcon(left, bottom, forceVisible, tag, icon);
	}
}
