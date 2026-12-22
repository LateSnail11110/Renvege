# LateRevenge

Revenge-System für **LateSMP** – Paper **26.3**, Java **25**, keine weiteren Abhängigkeiten.

Wer von einem Spieler getötet wird, kann seinen letzten Killer mit einem **Revenge Compass** verfolgen
(nur Richtungsanzeige, keine Teleportation). Gelingt die Rache, gibt es eine konfigurierbare Belohnung.

## Installation
1. `LateRevenge-1.0.0.jar` in den Ordner `plugins/` legen.
2. Server mit **Java 25** (Paper 26.3) starten.
3. `plugins/LateRevenge/config.yml` anpassen, dann `/revenge reload`.

## Selbst bauen
```
mvn clean package      # benötigt JDK 25 und Maven 3.9+
```
Die JAR liegt danach in `target/`. Ohne lokales Maven baut das beiliegende GitHub-Workflow
(`.github/workflows/build.yml`) die JAR bei jedem Push.

## Befehle & Rechte
| Befehl | Wirkung | Recht |
|---|---|---|
| `/revenge` | GUI öffnen | `laterevenge.use` (Standard: alle) |
| `/revenge track` | Verfolgung starten | `laterevenge.use` |
| `/revenge stop` | Verfolgung beenden | `laterevenge.use` |
| `/revenge info` | Letzten Killer anzeigen | `laterevenge.use` |
| `/revenge reload` | Config neu laden | `laterevenge.reload` (Standard: OP) |

`laterevenge.admin` enthält alle Rechte.

## Funktionsweise
- **Persönliche Liste:** Pro Spieler werden bis zu `revenge.max-entries` Killer gespeichert (UUID, Name, Todeszeit, Status).
  Ein Killer hat immer nur einen Eintrag. Verfolgt und gerächt wird der *letzte* Killer.
- **Verfolgung:** Dauer, Cooldown und Update-Intervall stehen in `tracking.*`.
  Ist das Ziel offline (oder per Vanish unsichtbar), pausiert die Zeit (`pause-while-target-offline`) und läuft bei
  der Rückkehr weiter. Auch Logout/Neustart des Verfolgers behält Restzeit und Cooldown.
- **Kompass:** Zeigt nur in derselben Welt auf das Ziel; in einer anderen Dimension dreht er sich. Er kann nicht
  gedroppt, in Kisten, Rahmen oder Bündel gelegt, gecraftet und bei Tod nicht verloren werden. Es gibt immer nur einen.
- **Revenge-Erfolg:** Tötest du deinen letzten Killer, wird der Eintrag *vor* der Auszahlung als erfolgreich markiert
  (keine Doppelbelohnung). Ist der Spieler tot oder offline, wird die Belohnung beim Respawn/Login zugestellt.
- **Anti-Farming** (`anti-farm.*`): Mindestzeit nach dem Tod, Sperre pro Spielerpaar (in beide Richtungen),
  Tageslimit, Mindestspielzeit des Gegners, gleiche IP, gleiches Scoreboard-Team, Selbsttode zählen nie.
  Hinweis: Hinter einem Proxy ohne IP-Forwarding haben alle Spieler dieselbe IP – dann `block-same-ip: false` setzen.
  Freunde, die absichtlich abwechselnd sterben, lassen sich nie ganz ausschließen; Paar-Sperre und Tageslimit
  begrenzen den Nutzen stark.
- **Daten:** `plugins/LateRevenge/data.yml`, asynchron und atomar geschrieben. Eine defekte Datei wird als
  `data.broken-<zeit>.yml` gesichert, nie überschrieben.

## Konfiguration
Alle Texte, GUI-Titel/-Items/-Slots, Kompassname, Belohnungen (Items, XP, Konsolenbefehle), Sounds, Partikel,
Actionbar und globale Ankündigung stehen in `config.yml`. Farben: `&a`, `§a` oder Hex `&#ff5555`.
Platzhalter: `{killer} {player} {time} {date} {ago} {online} {state} {distance}`.

## Performance
Es läuft kein Dauer-Task: Der Aktualisierungs-Task existiert nur, solange mindestens ein Spieler verfolgt.
Speichern wird pro Tick gebündelt und im Hintergrund geschrieben.
