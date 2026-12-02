# PocketLator – Changelog

## Phase 0 – 0.1.0 (Basis: Winlator Ludashi 5.0, Commit 3c19563)

**Neu**
- Eigene App: Paketname `io.pocketlator.rp`, Name „PocketLator“, eigenes Icon.
  Lässt sich parallel zu Winlator Ludashi installieren.
- Pfad-Patcher: Mitgelieferte Programme (ImageFS, Box64, PulseAudio, Vulkan-Wrapper) enthalten
  den festen Pfad `/data/data/com.winlator.cmod/…`. Beim Entpacken wird er Byte für Byte auf den
  neuen Paketnamen umgeschrieben (gleiche Länge, daher bleiben die Programme intakt).
- GitHub-Actions-Workflow „PocketLator APK“: baut bei jedem Push eine signierte APK.
- „Über“-Dialog zeigt PocketLator; alle Credits von Ludashi, Winlator usw. bleiben erhalten.

**Geändert**
- Der eingebaute Ludashi-Updater ist ausgeblendet und prüft nicht mehr online
  (er würde Ludashi-APKs mit anderem Paketnamen anbieten).

**Unverändert**
- Alle Ludashi-Funktionen, Treiber, Wrapper, Box64/FEX, Container, Shortcuts, HUD.
