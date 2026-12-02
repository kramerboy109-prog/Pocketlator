# PocketLator – Changelog

## 0.2.0 – Phasen 1–5 + Anleitung (Basis: Ludashi 5.0)

**Cursor (Phase 1)**
- Cursor-Empfindlichkeit 10–300 % global, pro Spiel und live im Spiel; getrennte Y-Geschwindigkeit.
- Beschleunigung getrennt für Stick und Touchpad, Stick-Deadzone, Präzisionstaste mit einstellbarem Tempo.
- Stick-Maus rechnet jetzt mit Nachkommastellen, langsame Bewegungen gehen nicht mehr verloren.
- Die globale Ludashi-Cursor-Geschwindigkeit gilt jetzt auch für Stick-als-Maus (vorher nur Touchpad).

**Retroid Pocket 6 (Phase 2)**
- Gerätepreset mit Erkennung; Vorschlag beim ersten Start; neue Container bekommen es automatisch.
- In-Game-Schnellmenü per Select + Start (umstellbar): FPS-Limit (30/40/60/90/120/unbegrenzt), Cursor, Info-Leiste, Auto-Tuner.
- Info-Leiste mit CPU-/GPU-Takt, Temperatur, Watt und Akku.

**Spiele (Phase 3)**
- „Optimieren“-Knopf in der Spielansicht: Cursor, Tweaks, Experte, Profile, Auto-Tuner.
- 29 Tweaks mit Hilfetexten (assets/pocketlator/tweaks.json, erweiterbar).
- Profile: speichern, anwenden, duplizieren, umbenennen, Export/Import (kompatibel mit Ludashi-Presets), zurücksetzen, vergleichen.
- Experten-Editor für Umgebungsvariablen mit 34 erklärten Vorschlägen.

**Optik & QoL (Phase 4)**
- Akzentfarbe, AMOLED-Theme im Preset.
- Fehlerbericht nach unerwartetem Spielende mit Log-Auszug und Hinweisen (assets/pocketlator/crash_hints.json).
- Backup/Wiederherstellen der PocketLator-Daten.
- **Neu: In-App-Anleitung** (Einstellungen → Anleitung): 12 Themen von „Erste Schritte“ bis „Auto-Tuner“.

**Auto-Tuner (Phase 5)**
- .exe-Analyse, Startprofil aus Regeln, Testlauf-Assistent mit Messung, Bewertung, Empfehlung, Verlauf.

**Bekannte Grenzen**
- Integer-Skalierung nicht umgesetzt (bräuchte Änderungen am nativen Renderer).
- GPU-Takt und Thermalzonen sind auf manchen Android-Versionen gesperrt – dann fehlen sie in der Info-Leiste.
- Watt-Messung nur ohne Ladekabel.

## 0.1.0 – Phase 0
- Eigene App-Identität (`io.pocketlator.rp`), Pfad-Patcher, CI-Build, Upstream-Updater deaktiviert.
