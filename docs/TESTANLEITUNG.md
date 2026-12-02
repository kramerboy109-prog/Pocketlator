# PocketLator – Testanleitungen

## Phase 0 – Umbenannte App

**APK holen:** GitHub → Repo → *Actions* → „PocketLator APK“ → neuester grüner Lauf → unten bei
*Artifacts* „PocketLator-NN“ herunterladen (ZIP, darin die APK) → auf den RP6 kopieren und installieren.

1. **Parallel-Installation:** Winlator Ludashi bleibt installiert. PocketLator installieren.
   Erwartung: Beide Apps sind da, PocketLator mit neuem Icon (Handheld mit grünem „P“).
2. **Erststart:** PocketLator öffnen, Einrichtung bis zum Ende durchlaufen lassen (ImageFS wird entpackt).
   Erwartung: keine Fehlermeldung.
3. **Container:** Neuen Container anlegen (x86_64 *und* Arm64EC, falls du beide nutzt). Starten.
   Erwartung: Wine-Desktop erscheint, **Ton funktioniert** (z. B. Startmenü-Klick oder ein Spiel mit Ton).
4. **Spiel:** Ein Spiel starten, das in Ludashi bereits läuft – einmal mit Turnip, einmal mit DXVK.
   Erwartung: läuft wie in Ludashi.
5. **Komponente laden:** In den Einstellungen eine andere Box64- oder Turnip-Version herunterladen und
   im Container auswählen. Erwartung: Spiel startet damit.
6. **Über-Dialog:** Einstellungen → Über. Erwartung: „PocketLator – Basiert auf Winlator Ludashi“,
   darunter alle bisherigen Credits.
7. **Update-Test (ab dem zweiten Build):** Neuere APK über die alte installieren.
   Erwartung: Installation ohne Deinstallieren, Container bleiben erhalten.

Wenn etwas nicht geht: Screenshot oder kurze Beschreibung + welcher Container-Typ / Treiber.

## Version 0.2.0 – alle Phasen

Neue APK wie oben holen und **über** die alte installieren (Container bleiben erhalten).

### A. Erster Start & RP6-Preset
1. App öffnen → es erscheint der Dialog „Retroid-Pocket-6-Preset“. Steht dort „erkannt“? → **Anwenden**.
   Erwartung: App wird schwarz (AMOLED) mit mintgrüner Akzentfarbe.
2. Einstellungen → ganz unten: Einträge **PocketLator** und **Anleitung** vorhanden?
3. Anleitung öffnen, mit Steuerkreuz + A ein Thema öffnen, mit B zurück. Ist alles lesbar und verständlich?

### B. Schnellmenü im Spiel
1. Spiel starten, **Select + Start** drücken → PocketLator-Menü erscheint. Steuerkreuz bewegt, ◀▶ ändert Werte, A wählt, L1/R1 wechselt Reiter, B schließt.
2. FPS-Limit auf **40** → läuft das Spiel gleichmäßig bei 40 (HUD einschalten zum Prüfen)?
3. Reiter Info-Leiste → einschalten. Siehst du CPU-/GPU-Takt, °C, Watt, Akku? (Was fehlt, bitte notieren.)
4. Wichtig: Kommen Select/Start im Spiel selbst noch normal an, wenn man sie **einzeln** drückt?

### C. Cursor
1. Spiel mit Maussteuerung + Steuerungsprofil „Stick als Maus“.
2. Schnellmenü → Cursor-Empfindlichkeit 50 % / 200 % → Unterschied spürbar?
3. Stick-Beschleunigung an → kleine Bewegungen langsam, große schnell?
4. Präzisionstaste z. B. R3 → gehalten = langsamer?
5. Touchpad (Bildschirm wischen) reagiert ebenfalls auf die Empfindlichkeit?

### D. Optimieren-Seite
1. Bibliothek → Spiel → **Optimieren (PocketLator)**.
2. Tweaks: z. B. „Turnip-Rendermodus: gmem“ setzen, Spiel starten → mehr FPS? Grafikfehler?
3. Profile: „Aktuelle Einstellungen speichern“, dann etwas ändern, Profil „Mit aktuellen vergleichen“ → Unterschiede gelb/grün markiert?
4. Experte: Variable hinzufügen (Vorschlagsliste erscheint), speichern, wieder löschen.

### E. Auto-Tuner (am besten mit einem Spiel, das schon läuft)
1. Optimieren → Auto-Tuner. Oben: stimmt die Analyse (DirectX-Version, Engine)?
2. Ziel „Stabile Ziel-FPS“, 40 FPS, Messdauer 30 s (zum Testen kürzer) → Plan zeigt Anzahl Läufe → **Starten**.
3. Im Spiel: ins Spielgeschehen → Select + Start → „Messung starten“. Oben läuft „● Messung …“.
4. Nach der Messung: Bewertung wählen → „Spiel beenden und weiter“ → App startet neu, Countdown, nächster Lauf startet.
5. Einmal mittendrin abbrechen (B / Spiel normal beenden) → später „Optimieren → Auto-Tuner“: Fortsetzen möglich?
6. Am Ende: Ergebnistabelle mit ★ beim Sieger, „Übernehmen“ → Spiel startet mit den neuen Einstellungen.

### F. Fehlerbericht
1. Ein Spiel absichtlich kaputt machen (z. B. Tweak „OpenGL-Version vortäuschen“ bei einem DX-Spiel ist harmlos – besser: ein Spiel, das ohnehin abstürzt).
2. Nach dem Absturz erscheint „… wurde unerwartet beendet“ mit Hinweisen und Log-Zeilen?

### G. Backup
1. PocketLator-Einstellungen → „PocketLator-Daten sichern“ → Datei speichern → „wiederherstellen“ → Profile noch da?

Bitte bei Problemen: was du gemacht hast, was passiert ist, Container-Typ, Treiber. Screenshots helfen.
