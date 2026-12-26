# VERGELIJKING.md — oud vs nu

Methode: git-historie (119 commits) + pickaxe (`git log -S`) per onderdeel, gecombineerd met code-lezing. Per onderdeel: oud | nu | verschil | gevolg | actie.

| Onderdeel | Oud | Nu | Verschil | Gevolg | Actie |
|---|---|---|---|---|---|
| Compose-versies | `foundation`/`foundation-layout` via material3 op 1.7.0→1.10.0; `ui`/`runtime` 1.12.1 | nu geforceerd 1.12.1 (constraints, `c749229`) | Mengeling van 1.10/1.12 foundation met 1.12.1 ui | `NoSuchMethodError FlowRow(...)` bij openen receiver/paneel | Gefixct en op tablet gevestigd/getest |
| `BookmarkRow.kt` | Toegevoegd in `82154c4` (“Add receiver bookmark row”), gebruikt in vroege receiver-panel | 0 oproepen na `88ecdaa` redesign | Oude bladwijzerweergave vervangen door `FrequencyMarkerBar`/`CompactBookmarkBar` | Dode code, mogelijk verwarring | Verwijderen (Ronde 2) |
| `LevelSliders` | Toegevoegd in `9e313cf` (“level faders under the waterfall”), gebruikt | 0 oproepen na `88ecdaa` | Niveau-bediening in `LevelControls` | Dode dubbele bediening | Verwijderen (Ronde 2) |
| `SdrDataSource` | Aanwezig, 48 kHz-WAV-hoofd, blokkerende `read()` (30 s, −1) | ongebruikt; `AudioRates.OUTPUT` 44,1 kHz | Haar contract/rate past niet bij de audio pipeline | Risico als iemand haar aankoppelt | Niet aanpakken/verwijderen beslist in Ronde 2 |
| Receiver-panel-opbouw | vóór `88ecdaa`: andersoortige panelopbouw | `88ecdaa`: nieuw dashboard, waterfal, markers, control menu | groot overschrijven | vroege knoppen/functies verdwenen of verdubbeld | Vergelijking per scherm in FUNCTIES.md; dode/dubbel achterna |
| Audio-service lifecycle | vóór `f65c423`: geen gedeelde `serviceRunning`; ACTION_STOP/`stop()`-pad | `f65c423`: `serviceRunning` + `stopInternal`-pad | fix voor dubbele start/stop-recursie | werkt (getest) | Registreren als gefixct |

## Open punten in deze vergelijking
- Per-component historie voor alle schermen (kaart, markers, diagnose, profielen, instellingen) is niet volledig doorzocht; deze tabel dekt de gebouwen/dubbelen die bij de inventaris bovenkwamen. Status: deels.
- Geen externe release/backup buiten git gevonden; de hele geschiedenis zit in deze repo.