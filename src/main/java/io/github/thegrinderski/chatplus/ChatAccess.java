package io.github.thegrinderski.chatplus;

import java.util.List;
import net.minecraft.client.multiplayer.chat.GuiMessage;

/** Zugriff auf die Nachrichtenliste des Chats (vom Mixin eingebaut). */
public interface ChatAccess {
	/** alle Nachrichten, neueste zuerst */
	List<GuiMessage> grinderschat$allMessages();

	/** sichtbare Zeilen, neueste zuerst */
	List<GuiMessage.Line> grinderschat$lines();
}
