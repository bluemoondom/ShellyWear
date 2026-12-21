# Shelly Wear – ovládání Shelly z hodinek Wear OS

*English version: [README.md](README.md)*

Samostatná aplikace pro hodinky s Wear OS 3+ (cílové zařízení: **Fossil Gen 6 Wellness, Wear OS 3.5**).
Komunikuje se zařízeními Shelly **přímo v domácí Wi-Fi**, bez cloudu a bez aplikace v telefonu.
Jazyky: **čeština, angličtina, francouzština, němčina**.

*Shelly Wear je nezávislý, neoficiální projekt. Není spojený s výrobcem zařízení Shelly, ten ho nepodporuje
ani neschvaluje; „Shelly“ je ochranná známka svého vlastníka.*

## Co umí

| Zařízení | Co jde dělat |
|---|---|
| Shelly Plug S (Gen1), Plus Plug S (Gen2), Plug S Gen3 a další zásuvky/relé | zapnout / vypnout, ukazuje příkon ve W |
| Shelly Color Bulb (Bulb RGBW / Duo RGBW) | zapnout / vypnout, jas (korunkou), **barva** (barevné kolo), **bílá** (3000–6500 K) |
| Shelly Vintage (a Duo, Dimmer) | zapnout / vypnout, jas (korunkou nebo tlačítky ±) |
| Shelly Plus H&T (Wi-Fi, na baterie) | teplota, vlhkost, baterie – přes paměť zásuvky Gen2/Gen3 (viz níže) |
| Shelly BLU H&T přes Bluetooth bránu | teplota, vlhkost, baterie, stáří měření |

Na hodinkách:
- **Hlavní obrazovka**: teploměr nahoře, pod ním zásuvky (přepínače) a světla.
  Klepnutím na přepínač světlo zapnete/vypnete, klepnutím na název otevřete detail.
- **Detail světla**: oblouk po okraji ukazuje jas, **otáčením korunky** jas plynule měníte.
  U barevných žárovek tlačítko palety (barevné kolo) a žárovky (odstíny bílé).
- **Barevné kolo**: klepněte na barvu na okraji, nebo otáčejte korunkou.
- Stav se obnovuje automaticky každých 20 s, dokud je aplikace na displeji.

## Jazyky

- Aplikace se řídí **jazykem hodinek** (Nastavení → Systém → Jazyky): čeština, angličtina, francouzština, němčina.
  Pro ostatní jazyky se použije angličtina. Podle jazyka se mění i desetinná čárka/tečka a stáří měření
  („před 6 min“, „6 min ago“, „il y a 6 min“, „vor 6 Min.“).
- V seznamu aplikací se ve všech jazycích jmenuje **Shelly Wear**; nadpis hlavní obrazovky se překládá
  (Domov / Home / Maison / Zuhause).
- Názvy zařízení jsou vaše (ze Shelly aplikace nebo přejmenované v hodinkách) a nepřekládají se.
- Texty jsou v `app/src/main/res/values*/strings.xml` (`values` = angličtina, `values-cs`, `values-fr`, `values-de`).
  Další jazyk přidáte zkopírováním jedné sady a přeložením.

## Instalace

Aplikaci dostanete do hodinek dvěma způsoby. Pro oba je nejdřív potřeba zapnout v hodinkách ladění.

### 1. Zapnout ladění na hodinkách
1. **Nastavení → Systém → Informace → Verze**, 7× klepněte na **Číslo sestavení**, dokud se neobjeví „Jste vývojář“.
2. **Nastavení → Možnosti pro vývojáře**: zapněte **Ladění ADB** a **Ladění přes Wi-Fi**.
   Po chvíli hodinky ukážou svou adresu, např. `192.168.1.23:5555`.
3. Hodinky a počítač musí být ve **stejné Wi-Fi**.

Pokud hodinky místo „Ladění přes Wi-Fi“ nabízejí **Bezdrátové ladění** (Wireless debugging), zvolte v něm
„Spárovat nové zařízení“ a nejdřív zadejte `adb pair <IP:port_pro_párování> <kód>`, potom `adb connect <IP:port>` jako níže.

### 2a. Hotové APK přes TinyADB (Windows, bez Android Studia)

Stačí soubor **`app-shellywear-for-install-with-adb.apk`** a **TinyADB** (Tiny ADB and Fastboot) –
malý zip s `adb` pro Windows, bez celého Android SDK.
(Stejně fungují i oficiální [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) od Googlu.)

1. Stáhněte **TinyADB** pro Windows ze stránky [tinyadb.com](https://www.tinyadb.com/) a zip rozbalte
   do nějaké složky, např. `C:\TinyADB` (jsou v něm `adb.exe`, `fastboot.exe` a několik souborů DLL). Nic se neinstaluje.
2. Zkopírujte `app-shellywear-for-install-with-adb.apk` do stejné složky, otevřete ji v Průzkumníku souborů,
   do adresního řádku napište `cmd` a stiskněte Enter. Otevře se příkazový řádek v této složce.
3. Připojte se k hodinkám (adresu opište z hodinek):

    `adb connect 192.168.1.23:5555`

    Poprvé se hodinky zeptají **Povolit ladění?** – potvrďte (zaškrtněte „Vždy povolit z tohoto počítače“).
    Pokud adb vypíše `failed to authenticate` nebo `unauthorized`, potvrďte dotaz na hodinkách a příkaz zopakujte.
    Příkaz `adb devices` pak ukáže `192.168.1.23:5555   device`.
4. Nainstalujte aplikaci:

    `adb -e install app-shellywear-for-install-with-adb.apk`

    `-e` pošle příkaz zařízení připojenému přes Wi-Fi (TCP/IP). Když se vypíše **Success**,
    aplikace **Shelly Wear** je v hodinkách. Pokud je přes Wi-Fi připojeno víc zařízení, použijte místo toho
    `adb -s 192.168.1.23:5555 install …`.
5. Nakonec `adb disconnect` a v hodinkách zase vypněte **Ladění ADB** (šetří baterii). Aplikace zůstane.

**Aktualizace na novější APK** – přidejte `-r`, aby seznam zařízení a heslo v hodinkách zůstaly:

```
adb -e install -r app-shellywear-for-install-with-adb.apk
```

Pokud adb vypíše `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, je nové APK podepsané jiným klíčem
(např. sestavené na jiném počítači). Nainstalovat ho jde jen po odebrání staré aplikace příkazem
`adb -e uninstall cz.shellywear` – **tím se smaže seznam zařízení a heslo uložené v hodinkách**. Pak znovu dejte
**Vyhledat v síti** a teploměr Plus H&T znovu propojte přes **Ukládat do zásuvky**.

### 2b. Sestavení ze zdrojového kódu v Android Studiu

1. Nainstalujte **Android Studio** (zdarma): https://developer.android.com/studio a otevřete tuto složku
   (**File → Open → ShellyWear**). Počkejte, až se projekt sám nastaví (stáhne Gradle a knihovny, poprvé to může
   trvat i 10 minut). Pokud Studio nabídne aktualizaci pluginu Android Gradle, můžete ji odmítnout i přijmout.
2. V Android Studiu dole v **Terminal**: `adb connect 192.168.1.23:5555`
   (pokud `adb` nenajde: Windows `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`,
   macOS `~/Library/Android/sdk/platform-tools/adb`). Na hodinkách potvrďte povolení.
3. Nahoře vyberte hodinky (např. *Fossil Gen 6*) a klikněte na zelené **▶ Run**. Aplikace se nainstaluje a spustí.

Vlastní APK pro způsob 2a (TinyADB) vytvoříte přes **Build → Build App Bundle(s) / APK(s) → Build APK(s)**;
soubor se uloží do `app/build/outputs/apk/`.

### Starší verze s názvem „Domov“
Pokud máte v hodinkách starší verzi této aplikace s názvem **Domov**, zůstane tam jako samostatná aplikace
(balíček `cz.domov.wear`). Odstraníte ji příkazem `adb -e uninstall cz.domov.wear` – zařízení pak najdete znovu přes Vyhledat v síti.

## První spuštění

1. Ujistěte se, že má hodinky **zapnutou Wi-Fi** (Nastavení → Připojení → Wi-Fi).
2. V aplikaci sjeďte dolů → **Nastavení → Vyhledat v síti**.
   Prohledání domácí sítě trvá asi 10 sekund a najde všechna Shelly, včetně teploměru
   za bránou (Plug S, který má BLU H&T přiřazený).
3. Zpět na hlavní obrazovku (přejetím zleva doprava) – hotovo.

Pokud něco nenajde, použijte **Přidat podle IP** (zadáte klávesnicí nebo hlasem).

Názvy se přebírají ze Shelly aplikace. Jinak je můžete změnit v **Nastavení → zařízení → Přejmenovat**.
Opakované vyhledání aktualizuje IP adresy, ale vaše názvy ponechá.

### Teploměr Plus H&T (jednorázové propojení)
Plus H&T šetří baterii, takže je skoro pořád uspaný a nedá se přečíst ani pingnout
(i při napájení přes USB se probouzí jen jednou za 5 minut). Aplikace mu proto nastaví,
aby **při každé změně teploty nebo vlhkosti sám zapsal hodnoty do paměti některé
zásuvky Gen2/Gen3**, která je pořád zapnutá. Hodinky pak čtou ze zásuvky.

1. Otevřete zadní kryt teploměru a **krátce stiskněte tlačítko**. Teploměr bude 3 minuty
   vzhůru (na displeji je symbol nastavení).
2. V aplikaci: **Nastavení → Vyhledat v síti**. Teploměr se teď najde (nebo použijte
   **Přidat podle IP**, např. `172.16.0.3`).
3. **Nastavení → (teploměr) → Ukládat do zásuvky** → vyberte zásuvku Gen2/Gen3.
4. Hotovo. Hodnoty se na hodinkách objeví hned a pak se aktualizují při každé změně.

Co se tím na teploměru nastaví: 4 akce (webhooky) volající na zásuvce
`/rpc/KVS.Set?key=domov_xxxxxx_t&value=${ev.tC}` apod. Najdete je v aplikaci Shelly
u teploměru v části Akce. Uložené hodnoty zkontrolujete v prohlížeči na adrese
`http://<IP-zásuvky>/rpc/KVS.GetMany` (klíče `domov_…_t`, `_h`, `_b`, `_ts`).

Důležité:
- Zásuvka, do které teploměr zapisuje, **nesmí mít zapnuté heslo** (teploměr se k ní
  přihlásit neumí) a měla by mít **pevnou IP** (rezervaci v routeru).
- Teploměr posílá data jen při změně větší než nastavený práh. Citlivost zvýšíte v aplikaci
  Shelly u teploměru nastavením nižšího prahu (u teploty jde až na 0,5 °C).
- Na hodinkách se u teploměru ukazuje „změna před X min“ – když se teplota nemění,
  údaj může být starší, ale stále platný.
- Pokud se změní IP zásuvky nebo teploměru, propojení zopakujte (Propojit znovu).

### Heslo
Pokud máte na Shelly zapnuté přihlášení, nastavte v aplikaci **Heslo zařízení** (jedno společné
pro všechna). Gen1 zařízení musí mít uživatelské jméno `admin`, Gen2/Gen3 ho mají vždy.
Heslo je uložené jen v hodinkách.

## Řešení problémů

**„Wi-Fi nedostupná“** – hodinky normálně používají Bluetooth přes telefon a domácí síť
nevidí. Aplikace si Wi-Fi vyžádá sama, ale Wi-Fi musí být v hodinkách povolená
(nastavení Wi-Fi na „Automaticky“ nebo „Zapnuto“) a hodinky musí znát heslo k vaší síti.

**Zařízení „Neodpovídá“ / „Nedostupné“** – zkontrolujte, že má Shelly stále stejnou IP.
Doporučuji v routeru nastavit Shelly **pevné IP (rezervaci DHCP)**. Případně stačí
znovu „Vyhledat v síti“.

**Teploměr Plus H&T se při vyhledání nenašel** – je uspaný. Krátce stiskněte tlačítko pod
zadním krytem a během 3 minut hledejte znovu (nebo ho přidejte podle IP).

**Propojení teploměru selhalo** – teploměr mezitím usnul (má jen 3 minuty). Stiskněte
tlačítko znovu a zopakujte krok „Ukládat do zásuvky“.

**U teploměru je „Čekám na první měření“** – zásuvka zatím nemá žádné hodnoty. Stiskněte
tlačítko na teploměru (pošle aktuální hodnoty) nebo zopakujte propojení.

**Hodnoty z teploměru se nemění** – zkontrolujte, že zásuvka nemá heslo a má stejnou IP
jako při propojení. V aplikaci Shelly u teploměru v Akcích musí být 4 akce s `KVS.Set`.

**Teploměr BLU H&T (Bluetooth)** – pokud byste ho někdy přidala: čte se automaticky přes
Bluetooth bránu (Plus Plug S / Gen3 zásuvku), stačí „Vyhledat v síti“.

**Barva se nezmění** – některé verze firmwaru žárovek vyžadují přepnutí režimu přes
nastavení; aplikace to dělá automaticky. Pomůže také aktualizace firmwaru žárovky.

## Kde co upravit

| Soubor | Co v něm je |
|---|---|
| `ui/MainViewModel.kt` | interval obnovování (`POLL_MS`), logika příkazů |
| `ui/LightScreens.kt` | citlivost korunky (`CROWN_PX_PER_PERCENT`), předvolby bílé (`WHITE_PRESETS`) |
| `data/ShellyApi.kt` | všechna volání API Shelly |
| `net/WifiConnector.kt` | vyžádání Wi-Fi na hodinkách |
| `res/values*/strings.xml` | texty aplikace v angličtině, češtině, francouzštině a němčině |

Technicky: Kotlin, Jetpack Compose for Wear OS 1.4, OkHttp, minSdk 30 (Android 11).
