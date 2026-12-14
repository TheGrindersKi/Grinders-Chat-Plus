# Grinders Chat Plus

Client-Mod für Minecraft **26.3** (Fabric): ein besserer Chat mit vielen Einstellungen, unendlichem Verlauf, Uhrzeit und einem Filter, der nur Spielernachrichten zeigt.

**Download:** [grinders-chat-plus-latest.jar](https://github.com/TheGrindersKi/Grinders-Chat-Plus/raw/downloads/grinders-chat-plus-latest.jar) (alle Versionen: Branch [`downloads`](https://github.com/TheGrindersKi/Grinders-Chat-Plus/tree/downloads))

## Installation

1. Fabric Loader **0.20.1** (oder neuer) für Minecraft 26.3 installieren.
2. In den `mods`-Ordner: `grinders-chat-plus-<version>.jar` und **Fabric API** für 26.3.

## Bedienung

| Was | Wie |
|---|---|
| Einstellungen öffnen | Taste **U**, `/chatplus` oder das Zahnrad ⚙ oben rechts im offenen Chat |
| Filter „Nur Spieler“ | Taste **I**, Knopf „Zeigen: Alle / Spieler“ im offenen Chat oder `/chatplus filter an\|aus` |
| Protokoll zum Testen | `/chatplus protokoll an\|aus` |
| Gespeicherten Verlauf dieses Servers löschen | `/chatplus verlauf leeren` |
| Einstellungsdatei neu einlesen | `/chatplus neuladen` |

Die Tasten lassen sich unter Optionen → Steuerung → „Grinders Chat Plus“ ändern.

### Einstellungen

- **Aussehen:** Hintergrundfarbe (Farbfeld klicken für Vorlagen oder `#RRGGBB` eintippen), Hintergrund-Deckkraft, Schriftfarbe, Schrift-Deckkraft, Schriftart, Schriftgröße, Zeilenabstand, Schriftschatten.
- **Größe & Platz:** Breite, Höhe bei offenem Chat, Höhe im Spiel, Abstand von links und von unten, Ausblenden und Ausblendzeit.
- **Verlauf:** Uhrzeit vor Nachrichten (Systemzeit, mit Sekunden), Farbe der Uhrzeit, Verlauf speichern, wie viel beim Beitreten geladen wird, Protokoll.
- **Filter:** Nur Spieler, eigene Nachrichten zeigen, nur echte Spieler (Absender muss in der Tabliste stehen), /msg markieren und Farbe, Filterknopf im Chat.

### Wie „Nur Spieler“ entscheidet

- Spielerchat, den Minecraft als Spielerchat liefert, ist immer Spielerchat.
- Viele Server schicken Chat als Servernachricht mit eigenem Format (`[Rang] Name » Text`, `<Name> Text`, `Name: Text`). Die Mod sucht den Namen vor dem Trennzeichen; mit „Nur echte Spieler“ muss er in der Tabliste stehen.
- Privatnachrichten erkennt sie an Formaten wie `[Name -> mir]`, `[Ich -> Name]`, `Name flüstert dir zu`, `[MSG]`, `Von Name:`.
- Weitere Muster lassen sich in `config/grinderschat/einstellungen.json` unter `privatePatterns` und `playerPatterns` als Regex eintragen (Spielername als Gruppe 1 oder `(?<name>…)`).

### Dateien

| Datei | Inhalt |
|---|---|
| `config/grinderschat/einstellungen.json` | alle Einstellungen |
| `config/grinderschat/verlauf/<server>.jsonl` | gespeicherter Chat pro Server |
| `config/grinderschat/protokoll/<server>_<datum>.log` | Protokoll (nur wenn eingeschaltet) |

## Screenshots

Die Bilder vom letzten Ingame-Test liegen auf dem Branch [`ci-screenshots`](https://github.com/TheGrindersKi/Grinders-Chat-Plus/tree/ci-screenshots).

## Mitgelieferte Schriftarten

Fira Sans, Comic Relief und Anonymous Pro (SIL Open Font License 1.1) sowie DejaVu Sans (freie Bitstream-Vera-Lizenz). Lizenztexte: `assets/grinderschat/font/LIZENZEN.txt` in der Jar.
