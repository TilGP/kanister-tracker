# Canister Tracker

Android app (German UI) to track fuel canisters with NTAG215 NFC stickers: refuel date and fuel type (Super+, Super, E10, 1:50) are stored on the tag, tapping it shows them. Reminders before the fuel is due (6 months by default, configurable per fuel type).

New blank tag: open the app, then hold the tag to the phone.

Build: `make docker-build` (no local SDK needed; APK in `app/build/outputs/apk/debug/CanisterTracker.apk`), or with JDK 17 + Android SDK: `make run` (phone via adb), `make test`.
Release: `make release VERSION=v1.0`.

License: GPL-3.0-or-later (see `LICENSE`).
