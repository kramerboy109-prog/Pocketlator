# PocketLator – Roadmap

Persönlicher Fork von [Winlator Ludashi](https://github.com/StevenMXZ/Winlator-Ludashi) für den **Retroid Pocket 6**
(Snapdragon 8 Gen 2 / Adreno 740, 1920×1080 @ 120 Hz). Basis: Ludashi `5.0`.

Legende: `[x]` erledigt · `[ ]` offen · `[~]` teilweise · `(U)` gab es schon in Ludashi, nur ergänzt/genutzt
Alles hier ist gebaut, aber **noch nicht auf dem Gerät getestet** – siehe [docs/TESTANLEITUNG.md](docs/TESTANLEITUNG.md).

## Phase 0 – Analyse & Build
- [x] Repo analysiert, Architektur zusammengefasst → [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md)
- [x] `upstream`-Remote, Basis 5.0 (bestätigt)
- [x] Paketname `io.pocketlator.rp`, App-Name „PocketLator“, eigenes Icon, parallel zu Ludashi installierbar
- [x] Pfad-Patcher für festverdrahtete `/data/data/com.winlator.cmod`-Pfade
- [x] Upstream-Updater deaktiviert, GitHub-Actions-Build mit fester Signatur
- [ ] Auf dem Gerät getestet

## Phase 1 – Cursor-Empfindlichkeit
- [x] Analyse: globale Cursor-Geschwindigkeit + pro Steuerungsprofil gab es schon (U)
- [x] Empfindlichkeit 10–300 % global, pro Spiel und live im Schnellmenü
- [x] Getrennte Y-Geschwindigkeit, Beschleunigung an/aus (Stick und Touchpad getrennt)
- [x] Deadzone für Stick-als-Maus, Sub-Pixel-Genauigkeit
- [x] Präzisionsmodus (Taste halten = langsamer, Tempo einstellbar; auch L2/R2 analog)
- [x] Gilt für Stick-als-Maus (Gamepad & Bildschirm-Stick) und Touchpad

## Phase 2 – Optimierung für den Retroid Pocket 6
- [x] Gerätepreset „Retroid Pocket 6“ mit Erkennung, Vorschlag beim ersten Start
- [x] Turnip 27 als Treiber, Wine auf den 5 schnellen Kernen (3–7), Box64 Intermediate
- [~] Controller-Mapping: der RP6-Controller ist ein Standard-Gamepad und funktioniert in Ludashi ab Werk (U); dazu Schnellmenü-Kombi + Präzisionstaste
- [x] Auflösungen 1920×1080, 1600×900, 1280×720 (U), 960×540 ergänzt
- [~] Skalierung: Seitenverhältnis halten / Strecken gibt es (U). Integer-Skalierung bräuchte Änderungen am nativen Renderer → nicht umgesetzt (960×540 = exakt 2×)
- [x] FPS-Limit 30/40/60/90/120/Unbegrenzt im Schnellmenü (Ludashi-Schieberegler kann 40 schon) (U)
- [x] Tastenkombination (Select+Start, konfigurierbar) öffnet PocketLator-Schnellmenü
- [x] Info-Leiste: CPU-/GPU-Takt, Temperatur, Watt, Akku (soweit lesbar); Ludashi-HUD hat Akku/Temperatur schon (U)

## Phase 3 – Erweiterte Optionen pro Spiel
- [x] Spielprofile: speichern, anwenden, duplizieren, umbenennen, exportieren/importieren, zurücksetzen
- [x] Tweak-Katalog (29 Optionen) für DXVK, VKD3D-Proton, Turnip/Mesa, Box64, FEX, Wine – mit Hilfetext, gruppiert
- [x] Experten-Editor für Umgebungsvariablen mit Vorschlagsliste und Erklärungen
- [x] Profilvergleich mit hervorgehobenen Unterschieden

## Phase 4 – Optik & Quality of Life
- [x] Spielebibliothek mit Covern, Spielzeit, zuletzt gespielt, Favoriten, Big-Picture (U); „Optimieren“-Knopf ergänzt
- [x] Upscaling/Schärfe: FSR1, SGSR, Lanczos, Post-FX, Frame-Generation im Renderer (U); anisotrope Filterung als Tweak ergänzt
- [x] HUD anpassbar: Elemente, Größe, Transparenz (U); Info-Leiste mit Position/Größe/Deckkraft ergänzt
- [x] AMOLED-Theme (U) + Akzentfarbe
- [x] Backup: Container (U) + PocketLator-Daten (Profile, Tuner-Verlauf, Einstellungen)
- [x] Verständliche Fehlerberichte nach Absturz (Log-Auszug + Hinweise aus erweiterbarer JSON)
- [x] In-App-Anleitung („So geht's“) mit 12 Themen

## Phase 5 – Auto-Tuner
- [x] Stufe A: .exe-Analyse (32/64 Bit, DirectX-Importe inkl. Engine-DLLs, Engine-Erkennung) → Startprofil aus JSON-Regeln (+ eigene Regeln unter /sdcard/PocketLator/tuner_rules.json)
- [x] Stufe B: Ziele Max-FPS / stabile Ziel-FPS (min. Verbrauch) / beste Optik bei ≥ X FPS
- [x] Messung per Schnellmenü: Ø-FPS, 1 %-Low, Frametime-Schwankung, Temperatur, Watt, FPS-Abfall (Throttling)
- [x] Bewertung Ja / Kleine Fehler / Kaputt per Controller; Absturz wird automatisch erkannt
- [x] Stufenweise Optimierung (Treiber → DXVK/VKD3D → Box64/FEX → Turnip-Rendermodus → Auflösung) mit Vorab-Schätzung
- [x] Ergebnistabelle, Empfehlung, „Übernehmen“ (auch als Profil), „Verwerfen“
- [x] Verlauf pro Spiel, Abbrechen/Fortsetzen jederzeit

## Danach (Ideen, erst nach Rückmeldung)
- [ ] Feinschliff nach Gerätetest
- [ ] Tuner-Stufe für Frame-Generation / Upscaler
- [ ] Spiele-spezifische Regel-Sammlung erweitern
