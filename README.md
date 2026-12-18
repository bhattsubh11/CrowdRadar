# People Radar

An offline crowd-density map for mass gatherings, built in seven stages.
This repository holds **Stage 1: Radar Logger**, an Android app that records what one phone
hears over Bluetooth, next to your hand counts, so that `k` (detectable devices per person)
can be measured.

Everything here is an estimate. A low count never means a place is safe.

## Build and install

Needs Android Studio (its JDK 21 and SDK 36). Open the folder in Android Studio and press
Run, or from PowerShell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest assembleDebug
.\gradlew.bat installDebug      # phone connected with USB debugging on
```

Runs on Android 8.0 and later. Scanning with the screen off needs Android 13 or later.

## Run a field session

**Before you go**

1. Open Radar Logger and grant the permissions.
2. Turn on Bluetooth and Location.
3. Follow the battery steps shown for your phone brand under *Before a long session*.
4. Turn off your own earbuds and watch, or note that you carried them. They get counted.
5. Charge the phone and leave *Scan with screen off* on.
6. Do a 2-minute trial indoors and check that the counts move.

**At the spot**

1. Pick a spot and mark out a counting area around it that you can see all of, for example
   a circle of 5 m radius (79 m²) or a measured stretch of lane. Write down its size in m²
   and the kind of crowd (market, metro, temple queue, fest). Stage 2 needs both.
2. Stand still, hold the phone the same way throughout (hand or chest pocket), and press
   **Start logging**. Wait 2 minutes: persistence is blank until then.
3. Every 5 minutes, count the people **inside the area** (tap **+1** for each), then press
   **Log count**. It writes the number into the next row and resets the tally to zero.
4. Add a note when conditions change: `packed, stuck`, `moving steadily`, `thinned out`.
5. Aim for at least 30 minutes per spot, and visit both quiet and busy times. Correlation
   cannot be measured from a crowd that never changes.
6. Press **Stop logging**, then **Share** to send the CSV to yourself.

**Count who is there, not who goes past.** The device count is a snapshot of who is nearby,
so it can only be compared with a snapshot of people. A tally of everyone passing over five
minutes is a flow, and mixing the two methods will spoil `k`. Use passing counts only if you
record them as such in the note and analyse them separately.

**Check the file**

```powershell
python tools/check_log.py path\to\radar_YYYYMMDD_HHMM.csv
```

It reports gaps, scan problems and screen-on against screen-off counts, and prints no
coordinates.

## CSV columns

One row per 10-second window. Files are `radar_YYYYMMDD_HHMM.csv` (local start time).

| Column | Meaning |
|---|---|
| `timestamp_utc` | End of the window |
| `window_s` | Actual window length |
| `lat`, `lon`, `gps_accuracy_m`, `speed_mps` | GPS only; blank if no fix in the last 15 s |
| `n_ads_total` | Advertisements heard |
| `n_unique_all` | Unique devices |
| `n_unique_rssi_gt_minus60` … `_minus90` | Unique devices whose strongest reading was above the threshold |
| `rssi_median`, `rssi_p90` | Over devices, using each device's strongest reading (dBm) |
| `persistence_60s` | Share of devices heard in the last 60 s also heard in the 60 s before; blank for the first 2 min |
| `n_unique_apple_mfr` | Devices sending Apple manufacturer data |
| `n_unique_other_mfr` | Devices sending only other manufacturer data |
| `battery_pct` | Battery level |
| `manual_count`, `note` | Filled only on the row after **Log count** or **Log note only** |
| `screen_on` | 1 or 0 at the end of the window |
| `scan_state` | `ok`, `bt_off`, `location_off`, `start_failed`, `failed_<code>` |
| `scan_config` | `catchall` or `unfiltered`, then `passive` or `active` |

In Stage 2, drop rows whose `scan_state` is not `ok`, and do not compare sessions that
differ in `scan_config`.

## Privacy

- Addresses are hashed (SHA-256 with a random salt, cut to 64 bits) as they arrive. Raw
  addresses are never stored.
- A new salt starts every 60 s. Each lives under 3 minutes, because persistence has to
  compare two minutes under one salt. Hashes older than 2 minutes are dropped.
- Addresses and hashes are never written to a file or log. A unit test checks this.
- The app has no internet permission. Data leaves only when you share a file.
- The app never connects to or pairs with another device. It asks for passive scanning
  (listen only) where the phone offers it; otherwise Android's normal scan may send a *scan
  request* asking an advertiser for more data.
- CSV files hold your GPS track. They are excluded from backup and ignored by git.

## If counts look wrong

| Symptom | Try |
|---|---|
| All zeros | Bluetooth and Location on? `scan_state`? |
| Zeros only with the screen off | Turn on *Scan with screen off* |
| Zeros even with the screen on | This phone may not handle the catch-all filter: turn *Scan with screen off* off and keep the screen on |
| Gaps in the rows | Battery settings for your brand; keep the app in recent apps |

## Layout

```
app/src/main/java/com/peopleradar/logger/
  core/      windowing, persistence, CSV: plain Kotlin, unit tested
  scan/      the BLE scan
  location/  GPS
  service/   foreground service and recording session
  ui/        Compose screens
tools/       check_log.py
```

Decisions and field results are in [NOTES.md](NOTES.md).
