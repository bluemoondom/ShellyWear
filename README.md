# Shelly Wear – control Shelly devices from a Wear OS watch

*Česká verze: [README.cs.md](README.cs.md)*

A standalone app for Wear OS 3+ watches (target device: **Fossil Gen 6 Wellness, Wear OS 3.5**).
It talks to Shelly devices **directly on your home Wi-Fi** – no cloud and no phone app needed.
Languages: **English, Czech, French, German**.

*Shelly Wear is an independent, unofficial project. It is not affiliated with, endorsed or supported by
the maker of Shelly devices; “Shelly” is a trademark of its respective owner.*

![Main screens: home with thermometer and plugs, lights, light detail, color wheel, white light, settings and the Plus H&T thermometer link](docs/screens.png)

## What it does

| Device | What you can do |
|---|---|
| Shelly Plug S (Gen1), Plus Plug S (Gen2), Plug S Gen3 and other plugs/relays | turn on / off, shows power in W |
| Shelly Color Bulb (Bulb RGBW / Duo RGBW) | on / off, brightness (crown), **color** (color wheel), **white** (3000–6500 K) |
| Shelly Vintage (and Duo, Dimmer) | on / off, brightness (crown or ± buttons) |
| Shelly Plus H&T (Wi-Fi, battery powered) | temperature, humidity, battery – via the memory of a Gen2/Gen3 plug (see below) |
| Shelly BLU H&T via a Bluetooth gateway | temperature, humidity, battery, age of the reading |

On the watch:
- **Home screen**: thermometer at the top, then plugs (switches) and lights.
  Tap a light’s switch to turn it on/off, tap its name to open the detail.
- **Light detail**: the arc around the edge shows the brightness; **turn the crown** to change it smoothly.
  Color bulbs also have a palette button (color wheel) and a bulb button (shades of white).
- **Color wheel**: tap a color on the ring, or turn the crown.
- The state refreshes automatically every 20 s while the app is on screen.

## Languages

![The app in Czech, French and German: home, light detail, settings and thermometer](docs/watch-languages.png)

- The app follows the **watch language** (Settings → System → Languages): English, Czech, French or German.
  Any other language falls back to English. The decimal separator and the reading age follow it too
  (“6 min ago”, “před 6 min”, “il y a 6 min”, “vor 6 Min.”).
- In the app list it is called **Shelly Wear** in every language; the home screen title is translated
  (Home / Domov / Maison / Zuhause).
- Device names are your own (from the Shelly app or renamed on the watch) and are not translated.
- Texts are in `app/src/main/res/values*/strings.xml` (`values` = English, `values-cs`, `values-fr`, `values-de`).
  To add a language, copy one set and translate it.

## Installation (one-off, about 20 minutes)

### 1. Android Studio on the computer
Download and install it for free: https://developer.android.com/studio
Open this folder (**File → Open → ShellyWear**) and wait until the project has set itself up
(it downloads Gradle and the libraries – the first time this can take up to 10 minutes). If Studio offers
to update the Android Gradle plugin, you can accept or decline.

### 2. Enable debugging on the watch
1. **Settings → System → About → Versions**, tap **Build number** 7 times until you see “You are now a developer”.
2. **Settings → Developer options**:
    - turn on **ADB debugging**,
    - turn on **Debug over Wi-Fi**. After a moment it shows an address,
      e.g. `192.168.1.57:5555`.
3. The watch must be on the **same Wi-Fi** as the computer.

### 3. Connect the computer to the watch
In Android Studio open the **Terminal** tab at the bottom and type (the address from the watch):

```
adb connect 192.168.1.57:5555
```

If `adb` is not found, use the full path:
- Windows: `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe connect 192.168.1.57:5555`
- macOS: `~/Library/Android/sdk/platform-tools/adb connect 192.168.1.57:5555`

Confirm **Allow debugging** on the watch (tick “Always allow from this computer”).

> If your watch offers **Wireless debugging** instead of Debug over Wi-Fi, choose “Pair new device” there
> and in the terminal first run `adb pair <IP:pairing port> <code>`, then `adb connect <IP:port>`.

### 4. Install the app
At the top of Android Studio select the watch in the device list (e.g. *Fossil Gen 6*)
and click the green **▶ Run**. The app installs and starts.

After installation you can turn debugging off again on the watch (saves battery). The app stays.

If you installed an earlier version of this app called **Domov** / **Home**, it stays on the watch as a separate app
(package `cz.domov.wear`). Remove it with `adb uninstall cz.domov.wear` – the devices are found again with Scan network.

## First start

1. Make sure **Wi-Fi is enabled** on the watch (Settings → Connectivity → Wi-Fi).
2. In the app scroll down → **Settings → Scan network**.
   Scanning the home network takes about 10 seconds and finds all Shelly devices, including a thermometer
   behind a gateway (a Plug S that has a BLU H&T assigned).
3. Go back to the home screen (swipe from left to right) – done.

If something is not found, use **Add by IP** (type it on the keyboard or by voice).

Names are taken from the Shelly app. You can change them in **Settings → device → Rename**.
Scanning again updates the IP addresses but keeps your names.

### Plus H&T thermometer (one-time link)
The Plus H&T saves its battery, so it is asleep almost all the time and can be neither read nor pinged
(even on USB power it wakes up only once every 5 minutes). The app therefore sets it up to
**write its values into the memory of a Gen2/Gen3 plug that is always on, on every change of temperature
or humidity**. The watch then reads them from the plug.

1. Open the thermometer’s back cover and **briefly press the button**. The thermometer stays awake for 3 minutes
   (its display shows the setup symbol).
2. In the app: **Settings → Scan network**. The thermometer is found now (or use
   **Add by IP**, e.g. `172.16.0.3`).
3. **Settings → (thermometer) → Store in a plug** → choose a Gen2/Gen3 plug.
4. Done. The values appear on the watch right away and then update on every change.

What this sets up on the thermometer: 4 actions (webhooks) calling on the plug
`/rpc/KVS.Set?key=domov_xxxxxx_t&value=${ev.tC}` etc. You can find them in the Shelly app
under the thermometer’s Actions. You can check the stored values in a browser at
`http://<plug-IP>/rpc/KVS.GetMany` (keys `domov_…_t`, `_h`, `_b`, `_ts`).

Important:
- The plug the thermometer writes to **must not have a password enabled** (the thermometer cannot
  log in to it) and should have a **fixed IP** (a DHCP reservation in the router).
- The thermometer only sends data when the change exceeds the configured threshold. To make it more sensitive,
  set a lower threshold for the thermometer in the Shelly app (down to 0.5 °C for temperature).
- On the watch the thermometer shows “changed X min ago” – when the temperature does not change,
  the value can be older but is still valid.
- If the IP of the plug or the thermometer changes, link again (**Link again**).

### Password
If you have login enabled on your Shelly devices, set the **Device password** in the app (one password shared
by all of them). Gen1 devices must use the user name `admin`; Gen2/Gen3 always do.
The password is stored only on the watch.

## Troubleshooting

**“Wi-Fi unavailable”** – a watch normally uses Bluetooth through the phone and cannot see the home network.
The app requests Wi-Fi by itself, but Wi-Fi must be allowed on the watch
(Wi-Fi set to “Automatic” or “On”) and the watch must know your network password.

**Device “Not responding” / “Unreachable”** – check that the Shelly still has the same IP.
A **fixed IP (DHCP reservation)** for your Shelly devices in the router is recommended. Otherwise just
run “Scan network” again.

**The Plus H&T was not found when scanning** – it is asleep. Briefly press the button under the back cover
and scan again within 3 minutes (or add it by IP).

**Linking the thermometer failed** – the thermometer went back to sleep in the meantime (it has only 3 minutes).
Press the button again and repeat “Store in a plug”.

**The thermometer shows “Waiting for the first reading”** – the plug has no values yet. Press the button on the
thermometer (it sends the current values) or link it again.

**The thermometer values do not change** – check that the plug has no password and still has the same IP
as when it was linked. The thermometer’s Actions in the Shelly app must contain 4 actions with `KVS.Set`.

**BLU H&T thermometer (Bluetooth)** – if you ever add one: it is read automatically through
the Bluetooth gateway (a Plus Plug S / Gen3 plug); just run “Scan network”.

**The color does not change** – some bulb firmware versions need the mode switched through
the settings; the app does this automatically. Updating the bulb firmware also helps.

## Where to change things

| File | What it contains |
|---|---|
| `ui/MainViewModel.kt` | refresh interval (`POLL_MS`), command logic |
| `ui/LightScreens.kt` | crown sensitivity (`CROWN_PX_PER_PERCENT`), white presets (`WHITE_PRESETS`) |
| `data/ShellyApi.kt` | all Shelly API calls |
| `net/WifiConnector.kt` | requesting Wi-Fi on the watch |
| `res/values*/strings.xml` | app texts in English, Czech, French and German |

Technical details: Kotlin, Jetpack Compose for Wear OS 1.4, OkHttp, minSdk 30 (Android 11).

*The images are simulated watch screens rendered from the app’s layout and texts
(416 × 416 px, the Fossil Gen 6 resolution); device names are examples.*
