# NetSwitch — Minimal 4G / 5G Switch & Widget

Ultra-lightweight native Android app for switching between **4G and 5G**:
- **Zero ads**, zero analytics, **zero internet permission**
- **0 MB background RAM** (no persistent service — Shizuku helper exits right after switching)
- **Clean Day/Night UI** using pure Android system theme (no Compose / AppCompat bloat)
- **2×1 Home Screen Widget** (left: one-tap 4G/5G toggle, right: `4636` Radio Info shortcut)
- **Quick Settings Tile** in notification shade
- **Dual SIM selector** (SIM 1 / SIM 2)

## How It Works
- **Without Shizuku (all Android 8+ phones):** Works instantly as a direct shortcut to hidden **Radio Info (`*#*#4636#*#*`)** and **Mobile Network Settings**.
- **With Shizuku (Android 12+):** True **one-tap** switching between `5G Auto`, `4G (No 5G)`, `5G Only`, and `4G Only` using `cmd phone set-allowed-network-types-for-users`.

## Build APK (No Android Studio Needed)
1. Upload this folder to a **GitHub** repository (`main` branch).
2. Open the **Actions** tab → **Build NetSwitch APK** runs automatically.
3. Download **`NetSwitch-release-apk`** from Artifacts and install the `.apk` on your phone.

*(Or open this folder in Android Studio and run **Build → Build APK(s)**.)*

## Shizuku Setup (Optional — for 1-Tap Toggle)
1. Install **Shizuku** from Play Store or GitHub.
2. Start Shizuku using **Wireless debugging** (no PC or root required).
3. Open **NetSwitch** → tap **Grant Shizuku Permission**.
4. Add the **4G / 5G Switch** widget to your home screen or the **4G/5G** Quick Settings tile to your notification shade.
