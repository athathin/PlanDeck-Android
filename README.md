<p align="center"><img src="docs/icon.png" width="96" alt=""></p>
<h1 align="center">PlanDeck for Android</h1>
<p align="center"><b>Notes, tasks and calendar, on the phone.</b></p>
<p align="center">
  <a href="https://github.com/athathin/PlanDeck-Android/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/athathin/PlanDeck-Android?label=release&color=7C5CFF"></a>
  <img alt="Android 8 and later" src="https://img.shields.io/badge/Android-8%2B-2B2F3A">
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/github/license/athathin/PlanDeck-Android?color=2B2F3A"></a>
</p>
<p align="center">
  <a href="https://github.com/athathin/PlanDeck-Android/releases/latest/download/PlanDeck.apk"><b>Download the APK</b></a> ·
  <a href="https://github.com/athathin/PlanDeck">PlanDeck for Windows</a> ·
  <a href="https://github.com/athathin/AppDeck#the-deck-apps">The Deck apps</a>
</p>

<p align="center"><img src="docs/screenshots/calendar.png" width="240" alt="Calendar"> <img src="docs/screenshots/updates.png" width="240" alt="Settings › System"></p>

PlanDeck for Android keeps your notes, tasks and calendar on the phone, with widgets and reminders. It works on its own, or connected to PlanDeck on your PC: then both have the same plan, synced over your home Wi-Fi (encrypted), and the phone keeps a copy for when you're out.

## Show, Don't Tell

| Feature | Preview |
| :-- | :-- |
| **Calendar**<br>Month, week and year, with holidays and your events. | <a href="docs/screenshots/calendar.png"><img src="docs/screenshots/calendar.png" width="240" alt="Calendar"></a> |
| **Settings**<br>Laid out like every Deck app's, with a light theme (Appearance) and Settings › System: updates by itself, Check now, the release notes, and Uninstall. | <a href="docs/screenshots/updates.png"><img src="docs/screenshots/updates.png" width="240" alt="Settings › System"></a> |

## Everything it does

- **Today**, **calendar**, **tasks** and **notes**, the same as on the PC.
- **Reminders** at their time, also with the PC off.
- **Widgets**: Today, Tasks, a Note, and a row of Add buttons; long-press the icon for quick add.
- **Quick add** in plain words ("pay rent friday", "call Nick tomorrow 5pm").
- **Connect to a PC** (optional): pairing by QR code, home network only, changes made away from home sent later.

## Downloads

- [**PlanDeck.apk**](https://github.com/athathin/PlanDeck-Android/releases/latest/download/PlanDeck.apk): the latest version, for Android 8 and later. Open it on the phone; Android asks once to allow installing apps from your browser or file manager.
- [All releases and their notes](https://github.com/athathin/PlanDeck-Android/releases).
- On the PC: [PlanDeck for Windows](https://github.com/athathin/PlanDeck).

## Updates

PlanDeck keeps itself up to date from this page's releases (**Settings › System**, on by default): once a day, when it opens, it downloads the latest release and hands it to Android's installer, which may ask you to confirm. After an update the **release notes** show what changed, once (*Don't show again* turns that off; Settings shows them any time). [Report a bug, request a feature, or share a thought](https://github.com/athathin/PlanDeck-Android/issues/new/choose).

## Build from source

With JDK 17 or later and the Android SDK (Android Studio has both):

```powershell
git clone https://github.com/athathin/PlanDeck-Android
cd PlanDeck-Android
.\gradlew.bat assembleRelease
```

Your own build is signed with your own key, so Android installs it only in place of the release APK after that one is removed (and the release updates won't install over your build).

## The Deck apps

PlanDeck for Android is one of the Deck apps: small Windows (and Android) apps that work offline, in the same look. [AppDeck](https://github.com/athathin/AppDeck) installs and updates all of them.

| | App | What it's for |
| :-: | :-- | :-- |
| <img src="https://raw.githubusercontent.com/athathin/AppDeck/main/docs/icon.png" width="32" alt=""> | [AppDeck](https://github.com/athathin/AppDeck) | One place for all the Deck apps: open, install, update and remove them, PC and phone. |
| <img src="https://raw.githubusercontent.com/athathin/BarDeck/main/docs/icon.png" width="32" alt=""> | [BarDeck](https://github.com/athathin/BarDeck) | A floating bar in place of the Windows 11 taskbar, with its own Start, search, Alt+Tab and quick settings. |
| <img src="https://raw.githubusercontent.com/athathin/ChatDeck/main/docs/icon.png" width="32" alt=""> | [ChatDeck](https://github.com/athathin/ChatDeck) | Offline AI chat on your own PC (Ollama), with a Code mode and a memory. |
| <img src="https://raw.githubusercontent.com/athathin/CleanDeck/main/docs/icon.png" width="32" alt=""> | [CleanDeck](https://github.com/athathin/CleanDeck) | Uninstaller that also removes the leftovers, with a backup of everything it removes. |
| <img src="https://raw.githubusercontent.com/athathin/DiskDeck/main/docs/icon.png" width="32" alt=""> | [DiskDeck](https://github.com/athathin/DiskDeck) | Shows what fills your drives as a map of blocks, with clean-up and duplicates. |
| <img src="https://raw.githubusercontent.com/athathin/FileDeck/main/docs/icon.png" width="32" alt=""> | [FileDeck](https://github.com/athathin/FileDeck) | File manager with tabs, two folders side by side, instant search, previews and fast copying. |
| <img src="https://raw.githubusercontent.com/athathin/GameDeck/main/GameDeck/Assets/icon.png" width="32" alt=""> | [GameDeck](https://github.com/athathin/GameDeck) · [for Android](https://github.com/athathin/GameDeck-Android) | Every PC game launcher in one library, with a controller-driven Big Picture mode. |
| <img src="https://raw.githubusercontent.com/athathin/MusicDeck/main/docs/icon.png" width="32" alt=""> | [MusicDeck](https://github.com/athathin/MusicDeck) · [for Android](https://github.com/athathin/MusicDeck-Android) | Music player for your own files, plus streaming from YouTube, SoundCloud and Bandcamp. |
| <img src="https://raw.githubusercontent.com/athathin/NetDeck/main/docs/icon.png" width="32" alt=""> | [NetDeck](https://github.com/athathin/NetDeck) | The devices on your network, watched from the tray, with alerts, health and tools. |
| <img src="https://raw.githubusercontent.com/athathin/PackDeck/main/docs/icon.png" width="32" alt=""> | [PackDeck](https://github.com/athathin/PackDeck) | Archive tool on 7-Zip: open, extract and create .zip, .7z, .rar and more from the right-click menu. |
| <img src="https://raw.githubusercontent.com/athathin/PlanDeck/main/docs/icon.png" width="32" alt=""> | [PlanDeck](https://github.com/athathin/PlanDeck) · **for Android** | Notes, tasks, calendar and reminders, with desktop sticky notes and a phone app. |
| <img src="https://raw.githubusercontent.com/athathin/SenseDeck/main/docs/icon.png" width="32" alt=""> | [SenseDeck](https://github.com/athathin/SenseDeck) | Hardware monitor: temperatures, loads, fans, battery and drive health, with history and alerts. |
| <img src="https://raw.githubusercontent.com/athathin/SpecDeck/main/docs/icon.png" width="32" alt=""> | [SpecDeck](https://github.com/athathin/SpecDeck) | Everything that's in your PC, part by part, with upgrade advice and reports that are safe to share. |
| <img src="https://raw.githubusercontent.com/athathin/SyncDeck/main/docs/icon.png" width="32" alt=""> | [SyncDeck](https://github.com/athathin/SyncDeck) · [for Android](https://github.com/athathin/SyncDeck-Android) | Keeps folders in step between your PC and phone over Wi-Fi, plus phone notifications and calls on the PC. |
| <img src="https://raw.githubusercontent.com/athathin/TapDeck/main/docs/icon.png" width="32" alt=""> | [TapDeck](https://github.com/athathin/TapDeck) · [for Android](https://github.com/athathin/TapDeck-Android) | Turns your phone into a button panel for your PC: programs, games, keys and more, one tap each. |
| <img src="https://raw.githubusercontent.com/athathin/TidyDeck/main/docs/icon.png" width="32" alt=""> | [TidyDeck](https://github.com/athathin/TidyDeck) | Boxes on your desktop that keep its files and shortcuts in order. |

## License

[MIT](LICENSE). Copyright (c) 2026 athathin.
