# BEVINDINGEN.md — bevindingen

Datum: 26-12-2026, Ronde 1 (code-lezing + uitvoering). Ernst: hoog/midden/laag. “Aangetoond” = via code of uitvoering waargenomen; “vermoed” = op basis van code, nog niet op apparaat/bevestigd.

## Bouw, tests en omgeving
- `./gradlew :app:assembleDebug` en `:app:testDebugUnitTest`: BUILD SUCCESSFUL (27 s), 171 unit-tests, 0 failures. Er zijn geen tests voor `PlaybackEngine`/`SdrAudioService`/`AudioPipeline`-lifecycle.
- Vorige crash `NoSuchMethodError FlowRow` bij openen receiver/paneel: opgelost door Compose foundation/foundation-layout en animation op 1.12.1 te alignen (commit `c749229`, `app/build.gradle.kts` constraints). Op tablet gevestigd: paneel opent, connect start `SdrAudioService` als foreground service (1 instantie), nette stop via ACTION_STOP zonder crash/loop.

## Audio/verbinding
| # | Bestand/regel | Probleem | Gevolg | Ernst | Status |
|---|---|---|---|---|---|
| 1 | `SdrAudioService.kt:83-133` | Geen null-intent- of `ACTION_PLAY`-zonder-connection-bijbeharing; valt door en geeft `START_STICKY` | Na systeemherstart zonder intent/geen connection: geen foreground/audio, 5-s deadline kan ANR/crash | hoog | gefixct in code (`null`- en `ACTION_PLAY`-zonder-connection → `stopSelf`); live-test nog open |
| 2 | `PlaybackEngine.kt:53-71` | `attach` start/service only als `!serviceRunning`; na pause/focusverlies niet opnieuw `ensureAudio` | Stream loopt, audio stil, UI toont “streamend”/stale notificatie | hoog | gefixct in code (`attach` zendt nu altijd `ACTION_PLAY`); live-test nog open |
| 3 | `PlaybackEngine.kt:56-84` + nieuw `AudioServiceStartPolicy.kt` | `startForegroundService` in achtergrond kan `ForegroundServiceStartNotAllowedException` geven; nu: defer en pas op vooruit opnieuw proberen, nooit als connectiefail | Connect blijft staan met pipeline; audio start zodra de app zichtbaar is (geen stilte/loop) | midden/hoog | gefixct in code (defer + retry bij vooruit; policy-unittest); live-integratie open |
| 4 | `PlaybackEngine.kt:111-118` + `SdrAudioService.kt:105-116` | `stop()` zet ACTION_STOP queued en de service deed daarna `stopInternal` async; die kon na een re-attach de nieuwe connection/pipeline stillen. Nu: engine doen één teardown vóór ACTION_STOP, service niet langer opnieuw disconnecten | Geen race meer; nieuwe sessie start via ACTION_PLAY na de queued STOP | midden | gefixct in code (single-owner teardown, stopInternal verwijderd); live race-test nog open |
| 5 | `ReceiverViewModel.kt:608-628` | Voor WebSDR wordt `attach` overgeslagen en de oude pipeline/service niet gestopt; mislukte reconnect laat pipeline op dode connection | Stilte/notificatie zegt nog “speelt” | midden | open |
| 6 | `AudioPipeline.kt:26-51` + `ReceiverViewModel.kt:609-617` | `start()` wist buffer niet; oude connection eerst weg dan nieuwe | Tot ~500 ms oud signaal; rate-wissel kan oude samples op new rate spelen | midden | open |
| 7 | `SdrAudioService.kt:105-116, 266-275` | `ACTION_STOP` roept `stopInternal` async voor `stopSelf`; `onDestroy` lost pipeline/connection niet op | Delft teardown; `stopInternal` aanroepers laten track/dienst draaien | midden | open |
| 8 | `SdrAudioService.kt:118-131` | `ACTION_PAUSE` doet ook resume; notificatie na focusverlies niet hergebouwd | Stale “Pause”/oude freq/modus | laag/midden | open |
| 9 | `SdrAudioService.kt:164-184` | `play()`/state niet gecontroleerd; alleen `ERROR_INVALID_OPERATION` behandeld | `ERROR_DEAD_OBJECT`/`BAD_VALUE` → loop, stilte, notificatie zegt speelt | laag | open |
| 10 | `BaseSdrConnection.kt:173, 219-226` | Watchdog/scope niet canceled in `connect()`-catch | Mogelijke leak bij directe caller/cancel-edge | laag | vermoed |
| 11 | `PlaybackEngine.kt:39-51`; `SdrDataSource.kt:53-54, 97` | `play()` ongebruikt en zet geen oude verbinding uit; `SdrDataSource` ongebruikt, 48 kHz-WAV-hoofd vs 44,1 kHz output, `read()` blokkeert 30 s | Verwarring/risico bij latere koppeling | laag | open |
| 12 | `AndroidManifest.xml:40-47`; `SdrAudioService.kt:81` | Service exported zonder permission; `onGetSession` geeft null | Elke app kan start/stop via intent; media controls niet werken | laag | open |
| 13 | `ServiceLocator.kt:24-28`; `BaseSdrConnection.kt:281-287` | OkHttp read-timeout 15 s vs stall-watchdog 20 s, geen ping | Idle WebSocket kan vóór watchdog dichtgaan → reconnect | laag | verifiëren |
| 14 | `ReceiverViewModel.kt:1150-1167, 1187-1219`; `ServiceLocator.kt:43` | `stop()` cancelled geen tune/drag-jobs; singleton engine + per-receiver VM, `onCleared → stop()` kan nieuwe sessie stoppen | Oude tune na stop/play; race bij wisselen | midden | open |

## UI/bouw
| # | Bestand/regel | Probleem | Gevolg | Ernst | Status |
|---|---|---|---|---|---|
| 15 | `ReceiverScreen.kt:594-614` | Breed lay-out: `Row(weight(1f))` sluit resterende hoogte op, ControlMenu `fillMaxHeight()` → hoogte 0 | ControlMenu onzichtbaar op breed scherm (tablet verifiëren) | hoog (indien waar) | vermoed |
| 16 | `ReceiverScreen.kt:1205-1218, 1304-1308` | Compacte waterfal gebruikt `maxWaterfallPx`; drag persentrum alleen op te slaan | Resize-grip heeft op telefoon geen zichtbaar effect | midden | vermoed |
| 17 | `ReceiverScreen.kt:1696-1711` | `update` roept `loadUrl` bij `reloadKey > 0` en zet key niet terug | Herhaalde reloads bij recomposition | midden | vermoed |
| 18 | `MapScreen.kt:149-154, 388-399` | “Near me”: geen feedback/toestemmingstoestand; sorteren op laatste locatie | Gevoelt als kapot | midden | aangetoond in code |
| 19 | `MapScreen.kt:523-544` | `addUserReceiver` fire-and-forget, geen error-UI | Mislukte toevoegen is stil | midden | aangetoond in code |
| 20 | `ReceiverScreen.kt:1596-1604` | Modus-`TextButton`s in toevoeg-dialog hebben geen geselecteerde staat | Onbekende gekozen modus (standaard USB) | laag | aangetoond in code |
| 21 | `ReceiverViewModel.kt:252, 928, 936-947, 1050-1057` | VFO-split alleen afgeleid, geen setter; VFOs alleen via tune/switch | Split meestal 0, geen onafhankelijke VFO B | midden | aangetoond in code |
| 22 | `BookmarkRow.kt:76, 187` | 0 oproepen (na redesign `88ecdaa`) | Dode code | laag | open (verwijderen) |
| 23 | `ReceiverScreen.kt:1096-1139` | `LevelSliders` 0 oproepen | Dode dubbele bediening | laag | open (verwijderen) |
| 24 | `ControlMenu.kt:528-543` | Decoder-knopen `enabled=false`, lege onClick | Bewust uitgeschakeld, maar geen actie | laag | bekende/gedrag |
| 25 | `WebradioProfilesScreen.kt:242, 250, 397, 503, 527, 591` | Hardgecodeerde taal in plaats van `StringKey` | Taal-inconsistent | laag | open |
| 26 | `ReceiverScreen.kt:830-839 vs 327, 735-780` | Verschillende toegestane frequentie-reeksen (band vs volledige bandbreedte) | Verwarrende grenzen | laag | open |
| 27 | `ReceiverScreen.kt:208-224` | Versteckte 1-dp `KeyboardView` vist focus/DPAD | A11y/focus-interferentie | laag | vermoed |
| 28 | `ReceiverScreen.kt:145, 175-181, 316-414` | `selectedTab` geschreven, inhoud via `showSheet` | Harmloos, maar dubbele bron van waarheid | laag | open |

## Wat gecheckt en correct
- Bounded buffers: `AudioBuffer` ~44.100 B (~500 ms, oudste eerst), waterfal max 1200 rijen, diagnose 120 s, connection flows bounded (512/64).
- Pipeline stop/start, resampler met fase, squelch op 44,1 kHz, reconnect-policy (4 pogingen, 2–16 s, guards), `onDestroy` ontmantelt track/reader/focus.
- Geen TX/PTT/opnemen in de app (RX ONLY), dus “nooit TX automatisch hervatten” is niet van toepassing.
- Op tablet gevestigd: build succesvol, paneel opent, audio-service start/stop werkt (zonder crash).