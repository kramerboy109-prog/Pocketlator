# PocketLator – Architektur-Überblick

Basis: Winlator Ludashi, Branch `5.0` (Stand 01.12.2026, Commit `3c19563`).
Java-/Kotlin-Paket bleibt `com.winlator.cmod` (nur die *Application-ID* ist neu: `io.pocketlator.rp`),
damit Upstream-Updates mergebar bleiben. Eigener PocketLator-Code liegt in
`app/src/main/java/com/winlator/cmod/pocketlator/`. Änderungen an Upstream-Dateien sind mit
`// PocketLator` markiert.

## Grober Ablauf

```
MainActivity (Bibliothek, Container, Einstellungen – größtenteils Jetpack Compose)
   │  Spiel/Shortcut starten
   ▼
XServerDisplayActivity  ── baut Umgebung, startet Wine, zeigt Bild, Sidebar/Schnellmenü, HUD
   ├─ XEnvironment + Komponenten (xenvironment/components): X-Server, PulseAudio/ALSA,
   │    SysV-SHM, GuestProgramLauncherComponent (startet Box64/FEX + Wine)
   ├─ Renderer: VulkanXServerView / NativeX11View (inkl. FPS-Limit, Upscaling-Shader, Frame-Gen)
   └─ Eingabe: ExternalController → WinHandler / InputControlsView / TouchpadView
```

## Wo liegt was?

| Bereich | Wichtige Dateien | Notizen |
|---|---|---|
| **Container** | `container/Container.java`, `ContainerManager.java`; UI: `ui/container/*` (`ContainerEditorV2.kt`, `ContainerAdvancedComposeDialog.kt`), `ContainerDetailFragment.java` | Einstellungen als JSON in `<container>/.container`. Wine-Version, Treiber, DX-Wrapper, Box64/FEX-Preset, Env-Variablen, Auflösung, CPU-Kerne … |
| **Shortcuts / Spiele** | `container/Shortcut.java`, `ShortcutPresetManager.java`; UI: `ui/shortcut/ShortcutEditorV2.kt`, `contentdialog/ShortcutSettingsDialog.java` | `.desktop`-Dateien; spielspezifische Werte im Abschnitt `[Extra Data]` (`getExtra/putExtra`). Seit dem letzten Upstream-Commit sind Spiel-Einstellungen von Container-Defaults isoliert. Export/Import von Spiel-Einstellungen existiert bereits (`ShortcutPresetManager`). |
| **Bibliothek** | `ui/library/*` (`LibraryComposeHost.kt`, `GameDetailComposeHost.kt`, `GameStats.kt`), `BigPictureActivity.java` | Cover (eigene/SteamGridDB/aus .exe via `core/ExeIconExtractor.java`), Spielzeit-Statistik, Big-Picture-Modus für Controller. |
| **Startlogik & Env-Variablen** | `XServerDisplayActivity.java` → `setupXEnvironment()` (ab Z. ~1227), `extractGraphicsDriverFiles()`, `extractDXWrapperFiles()`, `applyOpenGLDriverEnvVars()`; `core/EnvVars.java`; `xenvironment/components/GuestProgramLauncherComponent.java` | Reihenfolge: Basis-Variablen → Container/Shortcut-Env (`shortcut.getEffectiveEnvVars()`) → Treiber/Wrapper-Variablen (`WRAPPER_*`, `MESA_*`, `TU_*`) → Box64/FEX-Preset beim Prozessstart. |
| **Grafiktreiber** | `contents/AdrenotoolsManager.java`, `DriverPackageInstaller.java`, `RemoteDriverCatalog.java`, `OpenGLDriverManager.java`; Dialog `contentdialog/GraphicsDriverConfigDialog` | Turnip (Adrenotools, mitgeliefert: Turnip 27.0.0), System-Treiber über Vulkan-Wrapper, Zink/Freedreno für OpenGL. |
| **DXVK / VKD3D / D8VK / DDraw** | Assets `dxwrapper/`, `ddrawrapper/`; `contents/ContentsManager.java` (ladbare `.wcp`-Komponenten) | Mitgeliefert: DXVK 1.10.3 / 2.3.1, VKD3D 2.8 / 2.14.1, D8VK 1.0, cnc-ddraw, nGlide, D7VK. Weitere Versionen per Download. |
| **Box64 / FEX** | `box64/Box64PresetManager.java`, `fexcore/FEXCorePresetManager.java`; Assets `box64_env_vars.json`, `fexcore_env_vars.json` | Presets = Sätze von `BOX64_*` / FEX-Variablen; eigene Presets editierbar. Mitgeliefert: Box64 0.4.5, FEX 2611, WowBox64 0.4.2. |
| **Eingabe** | `inputcontrols/ExternalController.java` (Gamepad), `ControlsProfile.java`, `ControlElement.java` (Stick/Trackpad-Elemente), `widget/InputControlsView.java`, `widget/TouchpadView.java`, `winhandler/WinHandler.java` | Gamepad → XInput/DInput über WinHandler; Profile mit Bindings (auch „Stick als Maus“). **Cursor-Geschwindigkeit gibt es in 5.0 bereits global** (`cursor_speed`, Einstellungen) und pro Steuerungsprofil (`cursorSpeed`) – aber nicht pro Spiel, nicht X/Y-getrennt, ohne Deadzone/Präzisionsmodus. |
| **Schnellmenü / Sidebar** | `XServerDisplayActivity.java` (`setupSidebar*Controls`), `res/layout/*sidebar*` | Öffnet mit Back/Home-Taste. Enthält Grafik (FPS-Limit 30/60/90/120, Upscaling, Frame-Gen), HUD, Eingabe. |
| **HUD** | `widget/WinlatorHUD.java`, `widget/gpu/*` | FPS, Frametime, CPU, GPU-Last (KGSL), RAM, Akku, Akku-Temperatur, Ladezustand. |
| **Upscaling** | `cpp/winlator/renderer/vulkan/*` (Shader: FSR1, SGSR, Lanczos, Post-FX), `lsfg/`, `wfg/` | Läuft im App-Renderer (nicht im Spiel) – gute Basis für Phase 4. |
| **Backup** | `storage/StorageBackup.kt` | Backup/Restore existiert bereits. |
| **Stores** | `steam/`, `gog/`, `stores/` (itch.io) | Unverändert übernommen. |
| **Nativer Code** | `app/src/main/cpp/*` | Wird **nicht** angefasst (X11-Server, Renderer, Adrenotools, Steam-Client). |

## Besonderheit: Paketname
Mitgelieferte Binärdateien enthalten den festen Pfad `/data/data/com.winlator.cmod/files/imagefs/...`
(ImageFS: 322 Dateien, dazu Box64, PulseAudio, Vulkan-Wrapper). Ein anderer Paketname würde sie
kaputtmachen. Lösung: Application-ID mit **gleicher Länge** (17 Zeichen) und
`pocketlator/PackagePathPatcher.java`, der beim Entpacken jedes Archivs den Pfad Byte für Byte
ersetzt. Dateigrößen und ELF-Offsets bleiben gleich. Später heruntergeladene Komponenten (.wcp,
Treiber-ZIPs) laufen durch denselben Code.

## PocketLator-Module (`app/src/main/java/com/winlator/cmod/pocketlator/`)

| Datei | Aufgabe |
|---|---|
| `PocketSession.java` | Einziger Andockpunkt in `XServerDisplayActivity`/`MainActivity`: Sitzungsstart, Env-Hook, Tasten/Joystick, Absturz-Erkennung, Tuner-Fortsetzung |
| `CursorTuning.java` | Cursor-Empfindlichkeit, Y-Verhältnis, Beschleunigung, Deadzone, Präzisionsmodus (genutzt von `TouchpadView`, `InputControlsView`) |
| `PocketOverlay.kt` | Schnellmenü im Spiel + Info-Leiste + Tuner-Messung/Bewertung |
| `TweakEngine.java` + `assets/pocketlator/tweaks.json` | Tweak-Katalog, wird als letzter Schritt auf die Env-Variablen angewendet |
| `PocketShortcuts.java`, `ProfileStore.kt` | Profile, Snapshot/Reset/Vergleich |
| `tuner/ExeAnalyzer.kt`, `tuner/TunerRules.kt` + `assets/pocketlator/tuner_rules.json` | Stufe A: PE-Analyse und Startregeln |
| `tuner/TunerManager.kt` | Stufe B: Sitzungen, Stufen, Bewertung, Verlauf (`files/pocketlator/tuner/`) |
| `PocketFrameMeter.java`, `DeviceSensors.kt` | Messung (Frames aus dem HUD), Temperatur, Watt, Takt |
| `CrashReporter.java` + `assets/pocketlator/crash_hints.json` | Fehlerberichte |
| `DevicePreset.kt` | RP6-Preset |
| `PocketBackup.kt`, `PocketTheme.kt`, `EnvSuggestions.kt` | Backup, Akzentfarbe, Variablen-Vorschläge |
| `ui/*` | Bildschirme: Einstellungen, Optimieren (Spiel), Fehlerbericht, Anleitung (`assets/pocketlator/guide.json`) |

Texte: `tools/pocketlator/strings.py` erzeugt `res/values*/pocketlator_strings.xml` (DE/EN).

## Upstream-Updates holen
```bash
git fetch upstream
git merge upstream/5.0
```
Konflikte sind nur an den Stellen mit `// PocketLator` zu erwarten.
