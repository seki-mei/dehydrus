# Dehydrus
Read-only Android tag browser for a Hydrus Network export folder. See README.md for the file layout and sidecar formats.

## Rules
- Never write to the export folder. No INTERNET permission.
- `dehydrus.jks` is the signing key. Never commit it. Builds signed with another key can't update an installed app.
- Raise `versionCode` and `versionName` in `AndroidManifest.xml` for every build that gets installed. `build.sh` puts the version in the APK's filename; keep it there when handing the file over.
- No frameworks or build system: one HTML file, a few Java files, `build.sh`.

## Building
`build.sh` needs Ubuntu 24.04 packages (listed at its top). They are old, which causes most oddities:
- The SDK jar is API 23. Newer APIs need reflection, a compile-only stub in `stubs/`, or no `@Override`.
- `dalvik-exchange` can't handle lambdas, so use anonymous classes. Java 8 source level.
- targetSdkVersion stays recent, because Play Protect warns about apps that target old versions.

## Things that are easy to get wrong
- A synchronising Hydrus export folder deletes files it didn't create and restores changed ones. Metadata has to come from Hydrus's own txt/json sidecars.
- Hydrus doesn't refresh existing sidecars unless the export folder is set to always overwrite them.
- WebView skips to the start of a Range request by itself. `serve()` must return the stream from byte 0 with a 206.
- Don't swallow exceptions silently. `File.createTempFile` with a prefix under 3 characters throws, and a silent catch hid that every thumbnail save failed. Failures go to `Thumbs.problem`, shown in the menu.
- Never load many full-size images into the grid; it locks up the UI. `fallback()` allows two at a time.
- The viewer prevents default on touchstart. Without it, the browser's fling swallows the next tap.
- Tags are compared lowercase with `_` equal to space. Parentheses only group at the start of a token, so `saber_(fate)` is one tag.
- Files given to other apps go through `FileProvider` as a random token, never a path: paths and filenames contain tags. The token records live in the app's own storage.
- Selected and hidden files are kept by path. Ids change with every rescan.
- `Native` calls block the page until they return. Anything slow runs on a thread and answers with `emit()`.
- Entering the viewer resizes the page when the system bars go. The toolbar stays invisible until that settles.

## Theme
Gruvbox dark. Colours are CSS variables at the top of `index.html`; the same background is in `res/values/styles.xml` and `MainActivity.open()`.

## Tests
`tests/run.sh` after `build.sh`. Needs Python with Playwright, Pillow, and ffmpeg. It covers the scanner, thumbnail store and page in Chromium with a mocked `Native` bridge. `MainActivity` is not covered: check permission, thumbnails, video seeking, the back button, sharing and picking on a device.
