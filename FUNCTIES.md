# FUNCTIES.md — functie-inventaris

App: GlobalSDR (Android, Kotlin + Jetpack Compose), package `com.globalsdr`, versie 1.0.0 (versionCode 1).
Inventaris op 26-12-2026 (Ronde 1), op basis van code-lezing van `app/src/main/java`.
Status: ✅ werkt (code en/of test bevestigd) · ⚠️ waarschijnlijk defect/beperkt · ⛔ dode code · ❔ niet op apparaat getest.

## 0. Navigatie en model
- `GlobalSdrNavHost.kt:22-77` — state-based host (geen NavController/routes): `MapScreen` is root, `ReceiverScreen` bij geselecteerde receiver, `DiagnosticsScreen` als overlay. Terug van receiver → map, uit diagnose → receiver. `MarkersScreen` en `WebradioProfilesSheet` zijn overlays.
- Auto-select van `lastReceiverHash` binnen 10 s (`:27-42`).
- Deep link (`MainActivity.kt:73-90`) voegt een receiver toe en zet last, maar de auto-select loopt één keer: bij een al-open app navigeert een link niet naar die receiver ⚠️.

## 1. Kaart — `MapScreen.kt:106`
Knoppen/acties:
- Instellingen → taaldialoog `:314-317`
- Zoeken + ✕-wissen `:328-339`
- Sorteren (naam/land/online) `:345-354`
- Landenmenu + dialoog (Alle/landen) `:356-359, 570-590`
- Statusmenu (Alles/Online/Offline) `:361-377`
- Lijst/Map-schakelaar `:383-387`
- Vandaag/“Near me” (locatietoeste, sorteren op laatste bekende locatie; geen map-hercentrering) `:388-399, 149-154` ⚠️ bij geweigerde toestemming gebeurt er niets
- Vernieuwen `:400-403`
- Receiver toevoegen (dialog: naam, host, poort, share-link, protocol KIWI/OPENWEBRX/WEBSDR/WEB888/FMDX; Add pas bij host+poort) `:404, 487-548` ⚠️ mislukking wordt niet gerapporteerd
- Favorieten `:405-409`
- Per marker: tik → info-sheet `:795`; Connect `:813`; ★/☆ `:814`; verwijderen (alleen eigen receivers) `:816-818`
- Server-info-sheet (★, Close, Connect) `:592-603` / `ServerInfoSheet.kt:85-148`
- Lege staat → “zoek servers”/vernieuwen `:412-416`
Meters/readouts: aantal resultaten + laatste vernieuwing `:465-483`; online per marker `:808`; pin-kleur online/geselecteerd (`MapMarkers.kt:43-72`).
Achtergrond: refresh elke 30 min `:265-271`; health-checks in batches van 24, timeout 2,5 s, schrijft lokale overrides + online staat `:220-239`; camera-init/framing `:276-299`; MapView-lifecycle `:156-171`.
Verwacht: servers ontdekken/filteren/sorteren/favoriet maken, verbinden, eigen servers toevoegen/verwijderen, “near me” = sorteren op bekende locatie.

## 2. Receiver (SDR) — `ReceiverScreen.kt:124`, niet-web body `RadioBody` `:538-616`
Balk:
- Terug `:441`, statuspunten `:446-447`, Web-kijker `:449`, Markers+N `:451-459`, Diagnose `:460`.
Onderste nav (alleen telefoon, `compact && !isWeb` `:174-182`): DIAL → `DialPanel` `:818-958`; BAND → `BandSheet` `:303-314`; FUNCTIONS `:334-371`; LEVEL `:374-389`; SCOPE `:391-411`.
ControlMenu is altijd zichtbaar (`:604-614` → `ControlMenu.kt:76-732`) met klapbare blokken Frequentie/Modes/Audio/Display/Settings.
- DialPanel: knop `:845`, −/+: `:857-867`, stappen 10–5000 `:872-880`, fijn `:891`, MHz-veld `:903-908`, bandbreedte + reset `:910-921`, modechips `:930-947`, Band/Freq DB/Toevoegen `:949-956`.
- FUNCTIONS: VFO A/B `:340-349`, split `:350-354`, VFO wisselen `:355`, filterslider + reset `:357-364`, Freq DB/Toevoegen `:366-369`.
- LEVEL: volume/squelch/NR/attenuatie, blanker, gain-modus, RF-gain, waterfall-gain, notch `:960-1094`.
- SCOPE: waterfal-snelheid/contrast/gain `:1410-1471`, zoom in/out `:399-401`, center strongest `:402-404`.
- ControlMenu: frequentie-veld → dialog `:366-372, 735-780`, fijn-drag-strook `:396-416`, −/+ `:418-430`, stappen 1–100k `:431-441`, blaadje opslaan `:451`, bladwijzerlijst (tune/renamen/verwijderen) `:454-481`, moden + uitgeschakelde decoderknopen `:486-556`, filterslider + reset `:547-554`, volume/mute/squelch/NR/blanker/AGC/attenuatie `:559-615`, zoom +/−/FullBand/ZoomIn50 `:622-635`, min/max-niveau + spectrum-vastleggen `:643-667`, “onthoud instellingen” + reset `:670-684`.
- Overige sheets: Frequentie DB `:280-291, 1540-1570` (rij: tune/add), Toevoegen-frequentie `:293-301, 1572-1615`, Band-sheet `:1489-1538`.
- Foutkaart met opnieuw proberen/alternatief `:575-582, 1621-1664`; herconnect-balk `:560-562, 1667-1679`; Web-dialog `:226-246`; profielen-overlay `:250-256`; markers-overlay `:258-278`.
Meters/readouts: frequentie `:674-689`, mod/band/bw/split/step `:690-734`, S-meter + piek dB `:704-709, 757-816`, VFO A/B `:690-726`; bladwijzerbalk `:584-590` / `FrequencyMarkerBar.kt:103-225`; statusbalk SIG/S-level/piek/9-balken/UTC/connected/Reconnect (`ControlMenu.kt:241-315`); spectrum-as/ticks (`SpectrumCanvas.kt:268-299`); waterfal; “onder vinger” `:387`.
Achtergrond/taken: connect/retry/auto-reconnect (`ReceiverViewModel.kt:550-568, 638-649`); streamverzameling, waterfal-trim, audio-attach `:713-896, 615`; instellingen-persist debounce `:471-475`; knob/bandbreedte/tune debounce `:975-980, 1072-1078, 1198-1203`; `SdrAudioService` foreground-media (`audio/SdrAudioService.kt:35, 93-100`).
Verwacht: afstemmen/pan/zoom, mod/filter/gain/audio wijzigen, bladwijzers beheren, frequentie-db/bandpresets, markers/diagnose, VFO wisselen.

## 3. Receiver (WEB) — `isWeb`-branch `:186-195`, `WebPane.kt:1696-1711`
Alleen Reload (header `:1690-1697`; balk blijft Markers/Diagnose `:451-460`); geen afstemming; URL/fouten komen uit WebView. Verwacht: volledige browserview van de receiver-URL.

## 4. Markers — `MarkersScreen.kt:82`, entry `ReceiverScreen.kt:258-278`
- Terug `:129`; vernieuwen (uitgeschakeld tijdens lopende refresh) `:132-134`; tabs Combined/Per-server/Favorieten `:144-160`; rij-tik → detail `:346-366`; detail: Tune (huidige server) of Open server, uitgeschakeld zonder beide `:214-282, 267-279`; favorieten: open receiver / tune favoriet `:389-431`; Close `:280`.
Meters/readouts: refresh-voortgang + deelcount `:161-171`; samenvatting `:172-184`; rij:freq/mode/naam/server `:353-365`; detail:freq/mode/server/gevonden/onderliggend `:223-264`.
Achtergrond: `markerRepository.refresh(receivers, progress)` op demand `:104-118`.
Verwacht: markers browsen, op marker-frequentie aansluiten/tunen.

## 5. Diagnose — `DiagnosticsScreen.kt:41`, entry `:47-48`
- Terug `:59`; detectie-aan/uit `:72-76`; log delen `:104`; naar PC/exporteren + pad/toast `:105-113`; wissen `:114-117`.
Meters/readouts: counters frames/ongeldig/episoden `:77-96`; logpad + grootte `:92-96`; live rapport elke 1 s (`:47-52, 132`); geëxporteerd pad + PC-commando `:119-125`.
Achtergrond: 1-s `SystemDiagnostics.report()`-loop `:47-52`; logbestand.
Verwacht: counters inspecteren, log exporteren/sturen/wissen.

## 6. Webradio-profielen — `WebradioProfilesScreen.kt:114`, entry `ReceiverScreen.kt:250-256`
- Close `:202`; zoeken `:214-221`; categorie-chips `:228-235`; sorteren Naam/Frequentie `:247-252`; kaart-tik = activeren `:360`; ★ `:414-424`; ✎ `:426-430`; ✕ `:431-435`; profiel toevoegen `:293-307`; editor (naam/freq/modechips/bandbreedte/categorie-beschrijving/favoriet) `:491-611`, Opslaan `:571-610`, Annuleren `:570`; delete-bevestiging `:329-344`.
Meters/readouts: actief-profiel-markering `:138-144, 275, 377-385`; freq/band/mode/bw/categorie/beschrijving `:388-411`; validatieerrors `:506-507, 564-566, 577-580`.
Achtergrond: lokale store; 600 ms post-tune-verificatie `:149-170`.
Verwacht: bladeren/zoeken/bewerken/favoriet maken; activeren tunet receiver + bandbreedte. ⚠️ hardgecodeerde Nederlandse/Engelse labels in plaats van i18n (`:242, 250, 397, 503, 527, 591`).

## 7. Instellingen (dialoog) — `PreferencesDialog.kt:30`, entry `MapScreen.kt:566-568`
Taalregels `:47-65`, Klaar `:69`; vinkje bij huidige taal `:61-64`. Persist `AppLanguage`. Verwacht: taal kiezen, blijven bewaard.

## 8. Server-info-sheet — `ServerInfoSheet.kt:61`, entry `MapScreen.kt:592-603`
★ `:85`, Close `:86`, Connect `:142`, Close `:148`; info: naam/locatie/protocol/band/callsign/hardware/ranges/beschrijving/online/sw/host/standaardfreq/modus `:88-140`. Verwacht: server inspecteren, favoriet maken, verbinden.

## 9. Gedeelde onderdelen
- S-meter/piek: header (`:757-816`), statusbalk 9-balken/SIG (`ControlMenu.kt:265-283`), `LevelSliders` piek (`:1120-1124`) — cosmetisch dubbel.
- Bladwijzers: `CompactBookmarkBar` (`FrequencyMarkerBar.kt:103`) in gebruik; volledige `BookmarkRow.kt:187-421` heeft 0 oproepen ⛔.
- Levelbediening: `LevelControls` in gebruik; `LevelSliders` (`:1096-1139`) heeft 0 oproepen ⛔.
- `bandLabel`/`protocolLabel` herberekend in Map en Receiver (`MapScreen.kt:647-660`, `ReceiverScreen.kt:1482-1487`) — onderhouddrift.

## 10. Achtergrondtaken/diensten
- `SdrAudioService` (foreground, `mediaPlayback`): stream lezen, AudioTrack, notifications, focus, pause/resume/stop (`audio/SdrAudioService.kt`).
- `PlaybackEngine` (singleton): connect/attach/stop/tune/bandwidth (`audio/PlaybackEngine.kt`).
- `AudioPipeline` + `AudioBuffer` (bounded ~500 ms), resampler, squelch, NR/blanker/AGC/attenuatie, audio-diagnose.
- ReceiverViewModel: auto-reconnect (4 pogingen, 2–16 s), stream-watchdog, marker-refresh, diagnoserapport 1/s, settings-debounce.
- Map repository: health checks (24 per batch, 2,5 s), 30-min refresh, online/overrides.

## 11. Dubbelen / dode of inerte onderdelen (detail in BEVINDINGEN.md)
- Dubbel frequentie-invoer: DialPanel-veld ↔ ControlMenu-veld/`FrequencyInputDialog` ↔ AddFrequencyDialog (zelfde VM).
- Dubbel stap-grootte: 10/50/100/500/1000/5000 vs 1/10/100/1k/10k/100k.
- Dubbel reset-filter (3 plekken) en dubbel filter-slider (FUNCTIONS vs Modes).
- Dubbel gain-modus en dubbel volume/squelch/NR/attenuatie/blanker (LEVEL vs Audio-blok).
- Dubbel waterfall-gain (LEVEL vs SCOPE “Gain”).
- Dubbel center strongest (SCOPE vs scope-header); dubbel zoom (SCOPE vs header vs Display).
- `BookmarkRow.kt` ⛔ 0 oproepen; `LevelSliders` ⛔ 0 oproepen.
- Decoder-knopen `enabled=false` zonder actie (`ControlMenu.kt:528-543`) — bedoeld uitgeschakeld, maar geen actie mogelijk.
- “Near me” geen feedback bij geweigerde toestemming; “toevoegen” silenced failures; “toevoegen frequentie” modus zonder geselecteerd staat.
- Vermoed defect: WebPane reload-loop; compacte waterfal-hoogte heeft op telefoon geen zichtbaar effect; breed lay-out ControlMenu hoogte 0 (verifiëren op tablet).
- VFO-split alleen afgeleid (geen setter), dus meestal 0.