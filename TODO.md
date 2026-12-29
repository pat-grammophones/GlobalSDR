# TODO.md — GlobalSDR (Ronde 2 en verder)

Volgorde: hoogste ernst eerst. Elke komende fix: oorzaak repareren, automatische test toevoegen waar mogelijk, committen en VOORTGANG.md bijwerken.

## Audio (BEVINDINGEN 1–14)
- [x] 3. Achtergrond-`startForegroundService`: nu deferred bij niet-vooruit en opnieuw geprobeerd bij `onResume` (`AudioServiceStartPolicy` + `onAppForeground/onAppBackground`); policy-unittest (4 tests, totaal 175 roodloos). Live-integratie nog open (geen bereikbare receiver).
- [x] 4. Stop/start-race: engine (`PlaybackEngine.stop`) doet nu één teardown vóór ACTION_STOP; de service roept niet meer `stopInternal` (verwijderd), dus een queued STOP kan een re-attach niet meer stillen. Build/175 tests ok, install/smoke ok; live race-test nog open (geen bereikbare receiver).
- [x] 5. WebSDR/andere zonder-audio receivers: `establish` verbindt eerst en schuift daarna audio naar de nieuwe connection (`PlaybackEngine.attach` stopt de oude pipeline vóór de nieuwe start); bij WebSDR rolt `playback.detach()` de oude pipeline/service terug en wordt de oude connection pas na de swap disconnected. Bij mislukte auto-reconnect (non-retryable of retries op) gaat `playback.stop()` vóór de foutmelding. Expliciete wisseling die faalt houdt de oude audio (connect-before-swap: anders stille op een tijdelijke fout). Bewust niet in deze fix: bij een handmatige wissel op een WebSDR die faalt, blijft de oude pipeline draaien.
- [x] 6. `AudioPipeline.start`: buffer wissen + resampler/squelch resetten; connect-then-swap i.p.v. oude connection eerst weg. `start` wist nu de buffer (`buffer.clear()`) en zet de squelch-gate terug; een rate-wissel reset hetzelfde zodat geen ouder-raten-blocks in de buffer blijven. Nieuw `AudioPipelineTest` (2 tests, 183 totaal): start wist de oude buffer, rate-wissel wist de buffer en laat die leeg.
- [ ] 7. `ACTION_STOP`: teardown afwachten vóór `stopSelf`; `onDestroy` als safety net (pipeline.stop/disconnect/buffer.clear); één autoritatieve stop-path.
- [ ] 14. `stop()`: tune/drag-jobs cancelen; singleton engine vs per-receiver VM serialiseren of ownership-token.
- [ ] 8. Notificatiestaat apart houden van track-state; PAUSE/RESUME splitsen en notificatie hergebouwen bij focus/tune.
- [ ] 9. `AudioTrack`: `play()`/state controleren; elke negatieve write fatal (release/restart/notify).
- [ ] 10. Watchdog/scope canceled in `connect()`-finally (`BaseSdrConnection`).
- [ ] 11. Ongebruikte `play()` en `SdrDataSource` afgerond (verwijderen of contract/rate 44,1 kHz fixen).
- [ ] 12. Service `exported="false"` (of permission) en media-session/intent-filter overeenstemmen.
- [ ] 13. WebSocket read-timeout (15 s) vs stall-watchdog (20 s) verifiëren/en ping/keepalive toevoegen indien nodig.

## UI/bouw (BEVINDINGEN 15–28)
- [ ] 15. Breed lay-out: verifiëren of ControlMenu op tablet (840 dp+) hoogte 0 krijgt; repareren `ReceiverScreen.kt:594-614`.
- [ ] 16. Compacte waterfal-resize werken (`ReceiverScreen.kt:1205-1218, 1304-1308`).
- [ ] 17. WebPane reload-key resetten (`ReceiverScreen.kt:1696-1711`) — geen herhaalde `loadUrl`.
- [ ] 18. “Near me”: feedback/toestemmingstoestand (`MapScreen.kt:149-154, 388-399`).
- [ ] 19. Add-receiver: fout/succes tonen (`MapScreen.kt:523-544`).
- [ ] 20. Toevoegen-frequentie: geselecteerde modus tonen (`ReceiverScreen.kt:1596-1604`).
- [ ] 21. VFO-split: setter of expliciete afleiding/documentatie (`ReceiverViewModel.kt:252, 928, 936-947, 1050-1057`).
- [ ] 22–23. Dode code verwijderen: `BookmarkRow.kt`, `LevelSliders`; daarna build/testen.
- [ ] 24. Decoder-knopen: bedoeld uitgeschakeld — bevestigen of actie geven (`ControlMenu.kt:528-543`).
- [ ] 25. i18n webradio-UI (`WebradioProfilesScreen.kt:242, 250, 397, 503, 527, 591`).
- [ ] 26. Consistente frequentie-range (`:830-839` vs `:327, 735-780`).
- [ ] 27. Versteckte `KeyboardView` focus/a11y (`:208-224`).
- [ ] 28. `selectedTab`/`showSheet` dubbele bron opruimen (`:145, 175-181, 316-414`).

## Testen en verifiëren
- [ ] Live audio met de nieuwe build: play → stop → play/resume; 1 service, geen crash, geen loop. (Nu geblokkeerd: Kiwi-receivers geven “Did not respond”.)
- [ ] Automatische tests toegevoegd voor de repaired paden (service start/stop, attach/resume, pipeline buffer).
- [ ] Breed lay-out (840 dp+) en breedtes 360/768/1440, staand/liggend, testen.
- [ ] 30 min doorlopend gebruik + app naar achtergrond/terug.

## Administratie
- [ ] Build/deps/secret/duubelklassen-audit afronden (subagent stopte op rate-limit; build/tests wel ok).
- [ ] `VERGELIJKING.md` per-component voor alle schermen afronden.
- [ ] Per fix committen + VOORTGANG.md bijwerken.