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
- [x] Ronde 2 audio (finding 4): `PlaybackEngine.stop()` is nu single-owner van de teardown (disconnect/pipeline.stop) vóór ACTION_STOP; de service roept niet meer `stopInternal` async (verwijderd), zodat een queued STOP een re-attach niet meer kan stillen. Build/175 tests ok, install/smoke ok; live race-test open (geen receiver).

## Connectiediagnose (26-12)
- Waarom geen connectie: de app probeerde/selected Kiwi-seed ZL2BA (`zl2ba.proxy.kiwisdr.com:80`; eerder ZL2J `zl2j:80`). Port 80 geeft vanaf de tablet `connection refused`/timeout → die Kiwi-hosts zijn neer. De app kiest bij start een zulke seed in plaats van de gebruiker's server.
- De gebruiker's server `62.194.22.38:8073` is up en OpenWebRX: WS `/ws/` geeft 101, handshake + config + bookmarks, en na een `dspcontrol start` komt er audio (getest met een Python WebSocket-client).
- Bug in de app: de OpenWebRX-connect wachtte op het eerste audio-frame (`ready`) vóór het `dspcontrol start` te sturen → deadlock, 10 s timeout, fallback naar Kiwi. Fix: `OpenWebRxConnection.sendInitialHandshake` stuurt nu meteen een initial `start` (offset 0); daarna retune/tune naar de gevraagde freq/mode. Gebouwd, getest (175), geinstalleerd.
- Nog te verifiëren op de tablet: de app selecteert nu ZL2BA (dode Kiwi-seed); de gebruiker moet `62.194.22.38` (OpenWebRX) in de lijst selecteren en Connect draaien. Daarna hoort hij audio; de debug-logs zijn weer verwijderd.

## Open
- Live OpenWebRX-connect met de fix nog niet bevestigd omdat de app ZL2BA (dode Kiwi-seed) selecteert; selecteer `62.194.22.38` (OpenWebRX) en Connect, dan is de audio-test klaar.
- Audio findings 5–7 en 14 blijven open (WebSDR-pipeline, buffer-clear, teardown in onDestroy, tune-jobs/singleton-race).
- UI findings 15–21 en dode code 22–23 nog niet aangepast; breed lay-out ControlMenu op de tablet verifiëren.
- Volledige per-component historie voor alle schermen (deels in `VERGELIJKING.md`).

## Keuzes
- Compose-alignement als blocker-fix vóór Ronde 1: zonder fix openden schermen niet (crash), dus er was niets te testen; bestaand gedrag ongewijzigd, alleen versies gealigneerd.
- Dode code (`BookmarkRow`, `LevelSliders`) wordt verwijderd in Ronde 2: 0 oproepen, functie werkt elders.

## Volgende stap
- Ronde 2: audio findings 1/2/4/5 repareren + automaatest waar mogelijk; dode code verwijderen; bouwen/testen/op tablet verifiëren; per fix commit.