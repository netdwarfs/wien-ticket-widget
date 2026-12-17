# Wien & KlimaTicket – Pixel 10 Homescreen Widget

Ein natives Android-Homescreen-Widget im **ÖBB-Stil** für **Google Pixel 10** (Android 12–16 / Material You), das deine **Wiener Linien Jahreskarte**, dein **KlimaTicket Ö** und optional dein **VOR KlimaTicket MetropolRegion** direkt am Homescreen anzeigt.

## Features
- **ÖBB-inspiriertes Pixel 10 Design**: System-Corner-Radius (`system_app_widget_background_radius`), authentische Farbverläufe (Wiener Linien Rot, KlimaTicket Ö Smaragdgrün, VOR Petrol) und responsives Layout für **2×1**, **4×1**, **4×2 (Standard)** und **4×3 (großer direkt scanbarer Code)**.
- **1-Tap Kartenwechsel direkt am Widget**: Mit dem `⇄`-Button wechselst du direkt am Homescreen zwischen **Jahreskarte WIEN** und **KlimaTicket Ö** (oder legst zwei separate Widgets nebeneinander an).
- **Screenshot-Scanner (QR & Aztec)**: Screenshot aus WienMobil oder der ÖBB App auswählen – der QR- bzw. Aztec-Code wird lokal per ZXing automatisch erkannt und gestochen scharf gerendert (oder alternativ direkt als Bild übernommen).
- **Vorzeige-Modus (100 % Helligkeit)**: Tipp auf das Widget öffnet sofort den kontraststarken Vollbild-Modus mit maximaler Displayhelligkeit, Live-Uhrzeit und 1-Tap-Wechsel.
- **Direktstart offizieller Apps**: 1-Tap-Button direkt am Widget und im Vorzeige-Modus öffnet **WienMobil** (`at.wienerlinien.wienmobillab`), **ÖBB Tickets** (`at.oebb.ts`) oder **WESTbahn** (`at.westbahn.app`), falls bei einer Kontrolle die offizielle Live-Ansicht verlangt wird.

## Installation am Pixel 10

### Option 1: Direkt per ADB installieren
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Option 2: Selbst bauen
```bash
ANDROID_HOME=/opt/android-sdk gradle assembleDebug testDebugUnitTest
```

Danach die App **„Wien & KlimaTicket“** öffnen, deine Daten/Screenshots hinterlegen und auf **„Widget zum Pixel Homescreen hinzufügen“** tippen (oder am Pixel-Homescreen lange drücken → *Widgets* → *Wiener Linien & KlimaTicket*).
