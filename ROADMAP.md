# PocketLator – Roadmap

Persönlicher Fork von [Winlator Ludashi](https://github.com/StevenMXZ/Winlator-Ludashi) für den **Retroid Pocket 6**
(Snapdragon 8 Gen 2 / Adreno 740, 1920×1080 @ 120 Hz).

Legende: `[x]` erledigt · `[ ]` offen · `[~]` teilweise / in Arbeit

## Phase 0 – Analyse & Build
- [x] Repo analysiert, Architektur zusammengefasst → [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md)
- [x] `upstream`-Remote auf StevenMXZ/Winlator-Ludashi angelegt
- [~] Basis-Version geklärt (Empfehlung: aktuelle 5.0-Linie, wartet auf Bestätigung)
- [x] Eigener Paketname `io.pocketlator.rp`, App-Name „PocketLator“, eigenes Icon
- [x] Pfad-Patcher, damit mitgelieferte Binärdateien unter dem neuen Paketnamen laufen
- [x] Upstream-Updater deaktiviert (würde Ludashi-APKs anbieten)
- [x] GitHub-Actions-Workflow `PocketLator APK` mit stabil signierter APK
- [ ] Auf dem Gerät getestet: Installation parallel zu Ludashi, Container anlegen, Spiel starten

## Phase 1 – Cursor-Empfindlichkeit
- [ ] Bestehende Umsetzung (brunodev85 + Ludashi) vergleichen
- [ ] Empfindlichkeit global, pro Spiel und im Schnellmenü (10–300 %)
- [ ] Getrennt X/Y (optional), Beschleunigung an/aus
- [ ] Deadzone für Stick-als-Maus
- [ ] Präzisionsmodus (Taste gedrückt = langsamer Cursor)
- [ ] Gilt für Stick-als-Maus und Touchpad

## Phase 2 – Optimierung für den Retroid Pocket 6
- [ ] Gerätepreset „Retroid Pocket 6“ (Vorschlag beim ersten Start)
- [ ] Turnip-/Adreno-Defaults, Box64-Grundeinstellung
- [ ] Controller-Mapping für RP6-Tasten ab Werk
- [ ] Auflösungs-Presets 1920×1080 / 1600×900 / 1280×720 / 960×540 + Skalierungsmodus
- [ ] FPS-Limit 30 / 40 / 60 / 120 / Unbegrenzt
- [ ] Tastenkombination (konfigurierbar) öffnet Schnellmenü im Spiel
- [ ] HUD: Akku, Temperatur, CPU-/GPU-Takt (soweit auslesbar)

## Phase 3 – Erweiterte Optionen pro Spiel
- [ ] Spielprofile: alle Einstellungen pro Spiel
- [ ] Profile duplizieren, umbenennen, exportieren/importieren, zurücksetzen
- [ ] Recherche: unterstützte Optionen von DXVK, VKD3D-Proton, Box64, FEX, Wine, Turnip
- [ ] Schalter/Slider mit Hilfetext, gruppiert (Leistung / Kompatibilität / Grafik / Debug)
- [ ] Experten-Editor für Umgebungsvariablen mit Vorschlagsliste
- [ ] Profilvergleich mit hervorgehobenen Unterschieden

## Phase 4 – Optik & Quality of Life
- [ ] Spielebibliothek als Startseite (Cover, zuletzt gespielt, Spielzeit, Suche, Favoriten, Controller)
- [ ] Upscaling/Schärfe pro Spiel (machbare Varianten)
- [ ] HUD anpassbar (Werte, Position, Größe, Transparenz)
- [ ] AMOLED-Theme (echtes Schwarz), Akzentfarbe
- [ ] Backup & Wiederherstellen (Container, Profile, Einstellungen)
- [ ] Verständliche Fehlerberichte nach Absturz
- [ ] Weitere QoL-Vorschläge (erst fragen)

## Phase 5 – Auto-Tuner
- [ ] Stufe A: .exe-Analyse (32/64 Bit, DirectX-Version, Engine) → Startprofil aus JSON-Regeln
- [ ] Stufe B: Testlauf-Assistent mit Zielen (max. FPS / stabile Ziel-FPS / beste Optik)
- [ ] Messung: Ø-FPS, 1 %-Low, Frametime-Schwankung, Abstürze, Temperatur/Throttling
- [ ] Bewertung „Grafik in Ordnung?“ per Controller
- [ ] Stufenweise Optimierung mit Vorab-Schätzung der Testläufe
- [ ] Ergebnistabelle, Empfehlung, „Übernehmen“
- [ ] Verlauf pro Spiel, Abbrechen/Fortsetzen
