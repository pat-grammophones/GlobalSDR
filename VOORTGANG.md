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
- Geverifieerd op de tablet: `62.194.22.38` (OpenWebRX, 8073) geselecteerd en connected; audio loopt (AudioDiag: 44,1 kHz, RMS ~0,25, peak ~26361, clip 0%, glitches 0%, silenceMax 0,00 s). Sta op 161,975 USB (serverstart), niet 89,1.
- [x] Opgelost 26-12: naar 89,1 USB (bookmark B) — warme share-links retunen nu in dezelfde procesinstantie (gemoeid met `open()`-early-return op URL + `tune()` zonder reconnect bij STREAMING), bookmark-tik retunen (getest: 108,1), en de frequentie-invoer werkt via het grote veld én nu ook via de hint-regel zelf (tik op "Tap to enter a frequency" opent het keuzebord; getest 7,15 MHz). De server zit momenteel vol (`{"type":"backoff","reason":"Too many clients"}` voor directe clients) — de app toont dan "Reconnecting…", dat is server-side, niet een app-crash. Een verkeerd toevoegde gebruiker-receiver (`host` met port erin, uit het Add-receiver-test) is uit de app-data verwijderd; de app gebruikt de ingebouwde receiverbook-entry voor 62.194.22.38.

## Open
- Live OpenWebRX-connect + audio bevestigd (62.194.22.38, 161,975 USB, RMS ~0,25/peak ~26361, geen clip/glitches/stilte). Retunen (share link/bookmark/entry) is nu gefix en op de tablet getest; de server is tijdelijk vol, dus geen live-audio-test mogelijk.
- Audio findings 7 en 14 blijven open; 5 en 6 zijn gefix (zie hieronder).
- UI findings 15–21 en dode code 22–23 nog niet aangepast; breed lay-out ControlMenu op de tablet verifiëren.
- Volledige per-component historie voor alle schermen (deels in `VERGELIJKING.md`).

## Keuzes
- Compose-alignement als blocker-fix vóór Ronde 1: zonder fix openden schermen niet (crash), dus er was niets te testen; bestaand gedrag ongewijzigd, alleen versies gealigneerd.
- Dode code (`BookmarkRow`, `LevelSliders`) wordt verwijderd in Ronde 2: 0 oproepen, functie werkt elders.

## Pauze (26-12)
- Gebruiker stopt dit project tijdelijk om een nieuw project te starten. Staat is opgeslagen in git (`ccdc666`, gepusht): OpenWebRX deadlock-fix (initial `dspcontrol start`) geinstalleerd, verbinding met audio op 62.194.22.38 bevestigd (161,975 USB). Bij terugkeer: 89,1 retune/UI-gat eerst, dan audio findings 5–7/14.

## Ronde 2 — retunen + UI (26-12)
- [x] Warme share-link retunen zonder reconnect: `MainActivity` post nu de link naar `AppOpenRequests` (verwijderd het latere add/set-last dat de navigator kon ontwijken); `GlobalSdrNavHost` collected requests met een seq (`lastAppliedSeq`, `rememberSaveable`) en past ze toe voordat/terwijl het laatste receiver opent; `ReceiverViewModel.open()` retune in-place (URL-gelijk, STREAMING, niet door gebruiker gestopt) in plaats van de verbinding te sluiten. Getest: zelfde PID, 105,1/103,0/10,3 MHz via link; `tune()` herconnecteert nu als de verbinding niet STREAMING is (zoals bij "Too many clients").
- [x] App-bookmarks zichtbaar op de markerbalk: `FrequencyMarkerBar.buildFrequencyMarkers` neemt `userBookmarks` en `ReceiverScreen` levert `localBookmarks` (was alleen serverbookmarks+favorieten). Test: `FrequencyMarkerBarTest`. Getest: bookmark 2 (108,1) tikken retune daarnaar.
- [x] Frequentie-hint tikbaar: de "Tap to enter a frequency"-regel is nu zelf een klik (previously only the big box). Getest: tik op de hint opent het keuzebord; invoer 7,15 MHz / 112,3 MHz (buiten band → foutmelding) werkt.
- [x] Opdrachtgever's testdata opgeruimd: een verkeerde gebruiker-receiver met host `62.194.22.388073` (port erin) uit de app-data verwijderd.

## Ronde 2 — audio 5/6 (27-12)
- [x] WebSDR/andere zonder-audio receivers schuiven correct (`ReceiverViewModel.establish`): eerst verbinden, dan audio naar de nieuwe connection. Voor niet-WebSDR rolt `PlaybackEngine.attach` de oude pipeline stoppen vóór de nieuwe start; bij WebSDR (geen audio) doet `detach()` dat en wordt de oude connection pas daarna disconnected. Mislukte auto-reconnect: bij non-retryable fout of retries op `playback.stop()` vóór de foutmelding. Expliciete wisseling die faalt houdt bewust de oude audio (anders stille op een tijdelijke fout) — niet in dit commit.
- [x] `AudioPipeline.start` wist de buffer en reset de squelch-gate; een rate-wissel doet hetzelfde, zodat geen blokken van het oude sampletarief in de buffer blijven. Nieuw `AudioPipelineTest` (2 tests: start wist oude buffer; rate-wissel wist buffer en blijft leeg). Build/183 tests ok, APK gebouwd; live-audio-test nog geblokkeerd (server "Too many clients" / geen bereikbare receiver).
- [ ] Nog open: teardown in `onDestroy` (finding 7), tune/jobs-race en singleton-engine ownership (finding 14), breed lay-out ControlMenu (15), dode code (22–23).

## Volgende stap
- Ronde 2: audio findings 7 en 14 repareren + automatische test waar mogelijk; dode code verwijderen; bouwen/testen/op tablet verifiëren; per fix commit.