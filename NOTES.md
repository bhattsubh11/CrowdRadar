# Notes

## Stage 1 status (2026-12-19)

| Acceptance criterion | State |
|---|---|
| 2 h with the screen off on a mid-range phone, a row every 10 s | **Not done.** About 5 min screen off in forced Doze on an emulator: no gaps |
| No address or hash in any file or log, with a test | Done (`PrivacyTest`) |
| Unit tests for windowing, persistence, threshold counting | Done, 28 tests pass |
| README explains a field session | Done |

**Never yet run on a real phone.** The build is installed on a Motorola Edge 60 Pro
(Android 17) but has not been opened. The emulator has nothing advertising, so counting real
Bluetooth devices is untested.

First things to check on the phone:

1. `n_ads_total` above zero with the screen on. If not, the radio may not handle the
   catch-all filter: turn *Scan with screen off* off and compare.
2. Above zero with the screen off too (`python tools/check_log.py <file>` warns if not).
3. Then the 2-hour run.

## Decisions

- **Scan restarted every 4 min.** The test phone throttles scans after 5 min
  (`scan_timeout_millis=300000`), so "one scan, never restarted" would fade mid-session.
- **Catch-all filter instead of no filter.** Android suspends unfiltered scans with the
  screen off. There is one filter per advertisement field type, each with *empty data*:
  a type on its own is lost between app and Bluetooth service (seen on the Android 16
  emulator, fixed in the Android 17 code), leaving a blank filter and a suspended scan.
  Very rare advertisements with none of those fields are missed, screen on or off.
- **The app cannot detect a suspended scan.** `scan_state` stays `ok`; look for silent
  screen-off rows.
- **Screen-off scan rate.** Reading the test phone's Bluetooth code, a foreground-service app
  keeps low-latency mode with the screen off. Not measured; compare `screen_on` rows.
- **Passive scan** is requested where the phone offers it (by reflection, as SDK 36 lacks the
  method). Not verified over the air. Older phones scan actively, which sends scan requests,
  a small exception to "send nothing to non-app devices".
- **SDK 36, not 37.** Only the 36 platform is installed. Revisit with a newer Gradle plugin.
- **Persistence salts** rotate every 60 s but each lives up to about 170 s, so that both
  minutes being compared share one. Hashes are still dropped after 2 min.
- **Signal strength** per device is its strongest reading in the window.
- **Manufacturer split:** "other" means has manufacturer data, none of it Apple's. Devices
  with no manufacturer data are in neither column.
- **Log count** resets the tally, ignores a second tap until written, and is flushed if you
  press Stop first.
- **Three extra columns** after the spec's: `screen_on`, `scan_state`, `scan_config`.
- **Count occupancy, not flow**, for `k` (see README).

## Field results

| Date | Site and type | Area m² | Phone | Minutes | scan_config | Observations |
|---|---|---|---|---|---|---|
| | | | | | | |
