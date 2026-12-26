# Voortgang — GlobalSDR

## Huidige status
- Ronde 1 (in kaart brengen): AFGEROND. Inventaris in `FUNCTIES.md`, bevindingen in `BEVINDINGEN.md`, vergelijking in `VERGELIJKING.md`.
- Ronde 2 (werken maken): gestart met de hoogste ernst: audio-service lifecyclestart/-stop en dode code.

## Gedaan
- [x] Audio-fix (PlaybackEngine.serviceRunning) gebouwd, geinstalleerd op de tablet en getest: verbinding start `SdrAudioService` als foreground service (1 instantie), nette stop via ACTION_STOP zonder crash of startloop.
- [x] Crash "NoSuchMethodError FlowRow" bij openen van de receiver/panel opgelost: Compose foundation/foundation-layout en animation op 1.12.1 gealigned (commit c749229). App opnieuw gebouwd en geinstalleerd; receiver-paneel opent zonder crash.
- [x] Eerste werkende build geinstalleerd (v1.0.0, versionCode 1).

## Open
- Audio findings 1–14 in `BEVINDINGEN.md` (hoogste: 1, 2; midden: 3–7, 14).
- UI findings 15–21 (breed lay-out ControlMenu, waterfal-resize, WebPane reload, near-me/add-failures, VFO-split) en 22–28 (dode/dubbele code, i18n).
- `RECONNECT` na stop via UI niet definitief bevestigd (eerste poging na externe stop; opnieuw testen met app-egene stop).
- Volledige per-component historie voor alle schermen (deels in `VERGELIJKING.md`).

## Keuzes
- Compose-alignement als blocker-fix vóór Ronde 1: zonder fix openden schermen niet (crash), dus er was niets te testen; bestaand gedrag ongewijzigd, alleen versies gealigneerd.
- Dode code (`BookmarkRow`, `LevelSliders`) wordt verwijderd in Ronde 2: 0 oproepen, functie werkt elders.

## Volgende stap
- Ronde 2: audio findings 1/2/4/5 repareren + automaatest waar mogelijk; dode code verwijderen; bouwen/testen/op tablet verifiëren; per fix commit.