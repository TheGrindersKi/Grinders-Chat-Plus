# Hinweise für Claude

- Bei jeder Änderung an der Mod (Fix, neue Funktion, Umbau) die Version in
  `gradle.properties` erhöhen, im selben Commit:
  - Fehlerbehebung: letzte Stelle (0.1.0 → 0.1.1)
  - neue Funktion oder sichtbare Änderung: mittlere Stelle (0.1.1 → 0.2.0)
- Jede Version kurz in `CHANGELOG.md` eintragen (auf Deutsch, neueste oben).
- Antworten und Texte für den Nutzer auf Deutsch, auch Commits und Texte im Spiel.
- Gebaut und getestet wird über GitHub Actions (`build.yml`), inklusive Ingame-Test
  mit Screenshots auf dem Branch `ci-screenshots`.
- Downloads für den Nutzer immer als direkter Jar-Link, nie als ZIP (Actions-Artifact):
  `https://github.com/TheGrindersKi/Grinders-Chat-Plus/raw/downloads/grinders-chat-plus-<version>.jar`
  (die Pipeline legt die Jar nach jedem grünen Push auf `main` dort ab,
  dazu `grinders-chat-plus-latest.jar`).
- Jede Lieferung: Versionsnummer, Jar-Link, kurzes Changelog, Screenshots vom Ingame-Test.
- Minecraft-Quellen nachschlagen: Branch `probe/<name>` mit `.github/probe.txt` pushen
  (Workflow `api-probe`), Ausgabe steht im Log des Laufs.
