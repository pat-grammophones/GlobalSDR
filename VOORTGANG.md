# Voortgang — GlobalSDR

## Huidige status
- Ronde 1 (in kaart brengen): AFGEROND. Inventaris in `FUNCTIES.md`, bevindingen in `BEVINDINGEN.md`, vergelijking in `VERGELIJKING.md`.
- Ronde 2 (werken maken): gestart met de hoogste ernst: audio-service lifecyclestart/-stop en dode code.

## Gedaan
- [x] Audio-fix (PlaybackEngine.serviceRunning) gebouwd, geinstalleerd op de tablet en getest: verbinding start `SdrAudioService` als foreground service (1 instantie), nette stop via ACTION_STOP zonder crash of startloop.
- [x] Crash "NoSuchMethodError FlowRow" bij openen van de receiver/panel opgelost: Compose foundation/foundation-layout en animation op 1.12.1 gealigned (commit c749229). App opnieuw gebouwd en geinstalleerd; receiver-paneel opent zonder crash.
- [x] Eerste werkende build geinstalleerd (v1.0.0, versionCode 1).
- [x] Ronde 1-documentatie committen (`c04f7ac`: FUNCTIES.md, VERGELIJKING.md, BEVINDINGEN.md, VOORTGANG.md).
- [x] Ronde 2 audio (findings 1/2): `attach` zendt nu altijd `ACTION_PLAY` (looppende service via `startService`, anders `startForegroundService`); `ACTION_PLAY` zonder connection en null-intent stoppen netjes via `stopSelf` i.p.v. te idleren. Build succesvol; adb-test: beide gevallen eindigen in 0 service-instanties zonder app-crash. (De `RemoteServiceException` in de log komt van mijn adb-test die `startForegroundService` zonder connection gebruikte; de app vangt dit af in `attach`.)
- [x] Ronde 2 audio (finding 3): achtergrond-start wordt deferred (`AudioServiceStartPolicy`) en opnieuw geprobeerd bij `onResume`; `onAppForeground` raakt de pause/play-state van een draaiende service niet aan. Nieuwe build geinstalleerd, app start zonder crash; 175 unit-tests (4 nieuw) slagen. Live integratie nog open.

## Open
- Live stream met de NIEUWE build niet opnieuw opgestart: de beschikbare receivers (Kiwi ZL2J/ZL2P) gaven "Did not respond"; de app kon in deze sessie geen verbinding meer maken. Nieuwe build wel geinstalleerd: app opent zonder crash; `ACTION_PLAY` zonder connection en null-action via `startService` eindigen in 0 service-instanties zonder app-crash. De eerste build had live play/stop bevestigd; de nieuwe resume-pad is daarom compileer- en servicetest-geverifieerd, niet met live audio.
- Audio findings 4–7 en 14 blijven open (stop/start-race, WebSDR-pipeline, buffer-clear, teardown in onDestroy, tune-jobs/singleton-race).
- UI findings 15–21 en dode code 22–23 nog niet aangepast; breed lay-out ControlMenu op de tablet verifiëren.
- Volledige per-component historie voor alle schermen (deels in `VERGELIJKING.md`).

## Keuzes
- Compose-alignement als blocker-fix vóór Ronde 1: zonder fix openden schermen niet (crash), dus er was niets te testen; bestaand gedrag ongewijzigd, alleen versies gealigneerd.
- Dode code (`BookmarkRow`, `LevelSliders`) wordt verwijderd in Ronde 2: 0 oproepen, functie werkt elders.

## Volgende stap
- Ronde 2: audio findings 1/2/4/5 repareren + automaatest waar mogelijk; dode code verwijderen; bouwen/testen/op tablet verifiëren; per fix commit.