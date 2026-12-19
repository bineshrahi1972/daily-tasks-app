# Daily Lists (website)

The web version of the Daily Lists app: one file, `index.html` (plus a manifest and service worker so it
can be installed from the browser and works offline). Everything is stored in the browser.

Same features as the Android app: several lists, thin coloured rows, long-press drag, sub-items,
ticked items to the bottom, colour styles (fill / outline / stripe), a Recycle bin with Undo, duplicate skipping, voice input (Chrome), handwriting pad, scanning a paper
list (needs a Gemini key), day/night, background photo, print / PDF, backup file and **Google Drive backup**.

Backup files are the same format as the Android app, so you can move your lists between phone and web.

## Google Drive backup on the web
The site needs a Google OAuth **Client ID** (free, one time). Settings → Google Drive backup → "How to get a
Client ID" shows the steps:
1. console.cloud.google.com → create a project.
2. APIs & Services → Library → enable **Google Drive API**.
3. OAuth consent screen → External → add your Gmail address as a test user.
4. Credentials → Create credentials → OAuth client ID → Web application → add the site's address under
   *Authorised JavaScript origins* (e.g. `https://yourname.github.io`).
5. Paste the Client ID into Settings and tap **Back up now**.

From then on every change is saved by itself to `daily-lists-web-backup.json` a few seconds later (a cloud next to
the title shows the state). Google sign-in lasts about an hour; it is kept across reloads and renewed on your next tap.

The site only asks for the `drive.file` permission: it can see only the `daily-lists-web-backup.json` file it
creates, nothing else in your Drive. Google sign-in needs the page to be served over https (not opened as a
local file).
