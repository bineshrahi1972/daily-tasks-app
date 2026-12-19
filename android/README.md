# Daily Lists (Android)

Thin, colourful lists over your own background photo.

**Install:** copy `release/DailyLists-1.7.apk` to your phone and open it (allow "install unknown apps").

## Features
- Several lists side by side (swipe left/right): **Shopping** lists and **Tasks** lists, `+` to add more
- Very thin rows; row height and text size adjustable in Settings
- Any colour per item (24 presets + custom colour picker), shown three ways (Settings → Item colour style):
  **Fill** (whole row), **Outline** (coloured border, thick on the left) or **Stripe** (circle + thin stripe)
- Long-press and drag to reorder
- Sub-items (tap an item → Sub-items), with their own ticks and drag order
- Ticked items move to a collapsible "Completed" section at the bottom
- Voice input (mic button); "milk and eggs" becomes two items
- Custom background photo with dim slider
- Handwriting with a stylus or finger: keep your own handwriting in the list, or turn it into text
- Day / night button in the top bar
- Scan a paper list with the camera: each line becomes a shopping item or a task (Gemini reads handwriting; on-phone reader as fallback)
- Skips duplicates: an item already on the list isn't added again (a ticked one is moved back up)
- **Recycle bin** (bin icon in the top bar): deleted items, sub-items and lists are kept for 30 days and can be
  restored to where they were; every delete also shows an **Undo** button
- Backup: save, send (email/Drive/chat) and restore; API keys are never included
- **Google Drive backup:** Settings → Google Drive backup → Connect, pick a folder in your Drive. After that **every change** (add, tick, delete, colour…) is saved to `daily-lists-backup.json` by itself within ~3 seconds, and straight away when you leave the app; it retries if the internet is off. A small cloud next to the title shows saved / saving / not saved (tap it to save now)
- Print any list or all lists, or save as PDF (sample: screens/print-sample.pdf)
- English only

## Scanning paper lists
Settings → Scanning paper lists → paste a Gemini API key (free from aistudio.google.com) for good
handwriting reading. Without a key the phone's own text reader is used. The key stays on the phone.

## Website version
The same app as a web page is in [`/web`](../web/README.md). Backups (file or Google Drive) work in both.

## Build
```
cd android
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease
```
Screenshots: `./gradlew :app:testDebugUnitTest -Proborazzi.test.record=true` (written to `/screens`).
