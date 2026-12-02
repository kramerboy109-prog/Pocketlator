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
