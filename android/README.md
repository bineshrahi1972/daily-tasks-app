# Daily Lists (Android)

Thin, colourful lists over your own background photo, with AI price search for shopping.

**Install:** copy `release/DailyLists-1.3.apk` to your phone and open it (allow "install unknown apps").

## Features
- Several lists side by side (swipe left/right): **Shopping** lists and **Tasks** lists, `+` to add more
- Very thin rows; row height and text size adjustable in Settings
- Any colour per item (24 presets + custom colour picker); fill the whole row or just circle + stripe
- Long-press and drag to reorder
- Sub-items (tap an item → Sub-items), with their own ticks and drag order
- Ticked items move to a collapsible "Completed" section at the bottom
- AI price search (Gemini with Google Search, or ChatGPT with web search) across Woolworths, Coles, Aldi,
  Big W, Bunnings (+ optional others); the cheapest price and store appear next to the item,
  tap the price to compare all stores and open the product page
- Voice input (mic button); "milk and eggs" becomes two items
- Custom background photo with dim slider
- Handwriting with a stylus or finger: keep your own handwriting in the list, or turn it into text
- Day / night button in the top bar
- Scan a paper list with the camera: each line becomes a shopping item or a task (Gemini reads handwriting; on-phone reader as fallback)
- Skips duplicates: an item already on the list isn't added again (a ticked one is moved back up)
- Backup: save, send (email/Drive/chat) and restore; API keys are never included
- Print any list or all lists, or save as PDF (sample: screens/print-sample.pdf)
- English only

## Setup for prices
Settings → AI price search → choose Gemini (free key from aistudio.google.com) or ChatGPT
(key from platform.openai.com) and paste the key. Keys stay on the phone.

## Build
```
cd android
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease
```
Screenshots: `./gradlew :app:testDebugUnitTest -Proborazzi.test.record=true` (written to `/screens`).
