# Changelog

What changed in each version of PlanDeck. The newest version is always on the
[releases page](https://github.com/athathin/PlanDeck-Android/releases/latest), and PlanDeck installs it by itself (Settings › System).

## 0.2.6 (23 Dec 2026)

Fixed:
- When the PC's address changes, the phone finds it again by itself, also when the PC is on this phone's own hotspot. Before, it had
  to be paired again.

## 0.2.5 (23 Dec 2026)

- **Add widget**: a row of buttons for the home screen: quick add, new task, speak, new note and new event. On Android 12 and
  later it takes the colors of your wallpaper.
- A new task, event or note opens with the keyboard up, ready to type.

Fixed:
- Leaving a note with the phone's Back button or gesture lost what was typed since it was opened; it is saved now.
- Opening something new from a widget or shortcut while a note, task or event was open could mix up the two: the open one is
  now saved first.
- Reopening the app from the recent apps no longer repeats the shortcut or widget button that first opened it.

## 0.2.4 (22 Dec 2026)

Changed:
- Looking for a new version no longer runs into GitHub's limit of 60 checks an hour, which all your apps and devices on one connection
  share. If GitHub still says no, the app tells you when to try again instead of showing "403".

Fixed:
- Release notes that couldn't be loaded right after an update are shown the next time the app opens.

## 0.2.3 (22 Dec 2026)

Fixed:
- A search that is open shows changes that arrive from the PC.
- The + button always uses the lists as they are now.

## 0.2.2 (22 Dec 2026)

Fixed:
- A repeating task put off to a later day (an every-Monday task moved to Wednesday) skipped a week when it was done: it now comes back on
  the next Monday.

## 0.2.1 (19 Dec 2026)

- **Custom reminders**: "Custom…" in an event's reminder list sets one of your own, so many minutes, hours, days or weeks
  before (an all-day event: so many days before, at a time of your choice). They sync with PlanDeck on the PC.
- An all-day event's reminder two or more days before showed as "The day before"; it now says how many days.

## 0.2.0 (19 Dec 2026)

- **Light theme**: Settings › Appearance › Dark, Light or Follow the phone. Notes and events get light colors too.
- **New Settings**, laid out like every Deck app's: PC, Reminders, Calendar and Backup, then Appearance, System
  (updates, uninstall) and Support.
- **Uninstall** in Settings › System: Android asks before anything is removed.

## 0.1.1 (13 Dec 2026)

- Notes and events in a color of your own (picked on the PC) show in that color instead of purple.

## 0.1.0 (13 Dec 2026)

The first release on GitHub. Version numbers start again from 0.1.0 here.

New:
- **Updates**: PlanDeck installs new versions from GitHub by itself, once a day when it opens (Android may ask you
  to confirm; Settings › Updates, on by default). Check now, any time, from the same place.
- **Release notes** after each update: what changed, as updates and bug fixes, with a link to report a bug, request a
  feature, or share a thought. Settings › Updates shows them again, or turns them off.
