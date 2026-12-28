# Dehydrus
Offline, read-only tag browser for a Hydrus export folder on Android 8+.

- `assets/index.html`: all of the UI, sidecar parsing and search
- `src/app/dehydrus/Scanner.java`: folder walk, sidecar matching, index cache
- `src/app/dehydrus/MainActivity.java`: WebView shell, file access, thumbnail drawing
- `src/app/dehydrus/Thumbs.java`: thumbnail store
- `build.sh`: builds `dehydrus.apk`; the packages it needs are listed at the top

The signing key `dehydrus.jks` is not in this repository. Put your copy next to `build.sh` before building:
Android only installs an update if it is signed with the same key. Without one, `build.sh` makes a new key.
Raise `android:versionCode` in `AndroidManifest.xml` for each release.

## Sidecars
`a.jpg.json`, `a.jpg.tags.json`, `a.json`, or the same with `.txt`.
- txt: one tag per line
- json: every string under a key containing "tag"; without such a key, every string that isn't a URL
- no sidecar: comma-separated tags are read from the filename

Files and folders starting with a dot are ignored.
